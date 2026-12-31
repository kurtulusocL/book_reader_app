package com.kurtulusocl.bookreader.speech

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.kurtulusocl.bookreader.R
import com.kurtulusocl.bookreader.data.Book
import com.kurtulusocl.bookreader.data.BookRepository
import com.kurtulusocl.bookreader.data.SearchHit
import com.kurtulusocl.bookreader.search.BookSearcher
import com.kurtulusocl.bookreader.text.Chapter
import com.kurtulusocl.bookreader.text.BookSession
import com.kurtulusocl.bookreader.text.TextSkipOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Reads a book aloud, sentence by sentence, page after page.
 *
 * It owns the open book, so listening continues when the screen is left. Everything runs on the main
 * thread ([scope] must use the main dispatcher); the speech engine's callbacks are moved there first.
 * Pausing stops the speech and resumes at the start of the sentence that was being read.
 *
 * @param paragraphPauseMs silence between two paragraphs.
 * @param startSilenceMs silence before the first sentence of every start or resume; 0 for none.
 * @param sleepTimerCheckMs how often the sleep timer looks at the clock; short enough that it never ends much too late.
 * @param textOptions what to leave out of the text; a book that is open but not being read is opened again when
 * the options changed in the meantime.
 * @param speechText turns the text of a sentence into what is spoken (the pronunciation rules); the text on the screen
 * is not changed.
 * @param emptySentencePauseMs silence in place of a sentence whose spoken text is empty.
 * @param readingTime learns how fast the voice reads from the sentences that are read to their end.
 * @param defaultLanguageTag language used for a book whose language is unknown.
 */
class BookReaderEngine(
    context: Context,
    private val repository: BookRepository,
    private val speaker: Speaker,
    private val splitter: SentenceSplitter,
    private val settings: PlaybackSettings,
    private val paragraphPauseMs: Long,
    private val startSilenceMs: Long,
    private val sleepTimerCheckMs: Long,
    private val searcher: BookSearcher,
    private val scope: CoroutineScope,
    private val textOptions: () -> TextSkipOptions,
    private val readingTime: ReadingTimeEstimator,
    private val speechText: (String) -> String,
    private val emptySentencePauseMs: Long,
    private val defaultLanguageTag: String = Locale.getDefault().language,
    private val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime,
) : PlaybackController, SpeakerListener, AudioFocusController.Listener {

    private val appContext = context.applicationContext
    private val focus = AudioFocusController(appContext, this)

    private val mutableState = MutableStateFlow(PlaybackState(speechRate = settings.speechRate))
    override val state: StateFlow<PlaybackState> = mutableState.asStateFlow()

    private var book: Book? = null
    private var session: BookSession? = null
    private var locale: Locale = Locale.getDefault()
    private var sentences: List<Sentence> = emptyList()
    private var sentenceIndex = 0
    private var loadedTextOptions: TextSkipOptions? = null

    /** The sentence whose reading started last, and when; used to measure how fast the voice reads. */
    private var measuredRun = NO_RUN
    private var measuredIndex = NO_INDEX
    private var measuredStartedAt = 0L

    /** Identifies one batch of queued sentences; callbacks of an older batch are ignored. */
    private var runCounter = 0
    private var activeRun = NO_RUN

    private var resumeAfterFocusLoss = false
    private var noisyReceiverRegistered = false
    private var openJob: Job? = null
    private var navigationJob: Job? = null
    private var saveJob: Job? = null
    private var sleepJob: Job? = null

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            pause()
        }
    }

    init {
        speaker.listener = this
    }

    // ---- PlaybackController ----

    override fun open(bookId: String) {
        val current = mutableState.value
        val alreadyThere = current.bookId == bookId &&
            current.status != PlaybackStatus.FAILED &&
            (session != null || current.status == PlaybackStatus.LOADING) &&
            (loadedTextOptions == textOptions() || current.status == PlaybackStatus.PLAYING)
        if (alreadyThere) return
        openJob?.cancel()
        navigationJob?.cancel()
        openJob = scope.launch { loadBook(bookId) }
    }

    override fun play(): Boolean {
        val current = mutableState.value
        if (current.status == PlaybackStatus.PLAYING) return true
        if (!canStart()) return false
        if (!focus.request()) return false

        resumeAfterFocusLoss = false
        registerNoisyReceiver()
        mutableState.update { it.copy(status = PlaybackStatus.PLAYING, sessionActive = true, messageRes = null) }
        if (sentences.isEmpty()) {
            navigationJob?.cancel()
            navigationJob = scope.launch { continueToNextPage() }
        } else {
            speakFromCurrent()
        }
        return true
    }

    override fun playFrom(pageIndex: Int, charOffset: Int): Boolean {
        if (mutableState.value.status == PlaybackStatus.PLAYING) {
            moveTo(pageIndex, charOffset)
            return true
        }
        if (!canStart()) return false
        moveTo(pageIndex, charOffset, startReading = true)
        return true
    }

    /** True when a loaded book can be read aloud now; otherwise the reason is put in the state. */
    private fun canStart(): Boolean {
        val current = mutableState.value
        if (current.status != PlaybackStatus.READY) return false
        if (!current.hasText) {
            mutableState.update { it.copy(messageRes = R.string.reader_text_missing) }
            return false
        }
        if (current.languageSupport != LanguageSupport.AVAILABLE) {
            mutableState.update { it.copy(messageRes = R.string.error_voice_missing) }
            return false
        }
        return true
    }

    override fun pause() {
        resumeAfterFocusLoss = false
        pauseInternal(abandonFocus = true)
    }

    override fun stop() {
        resumeAfterFocusLoss = false
        cancelSleepTimer()
        pauseInternal(abandonFocus = true)
        mutableState.update { it.copy(sessionActive = false) }
    }

    override fun nextSentence() {
        skipSentence(1)
    }

    override fun previousSentence() {
        skipSentence(-1)
    }

    override fun nextPage() {
        moveTo(mutableState.value.pageIndex + 1, 0)
    }

    override fun previousPage() {
        moveTo(mutableState.value.pageIndex - 1, 0)
    }

    override fun goToPage(pageIndex: Int) {
        moveTo(pageIndex, 0)
    }

    override fun goToPosition(pageIndex: Int, charOffset: Int) {
        moveTo(pageIndex, charOffset)
    }

    override fun setSleepTimer(minutes: Int?) {
        cancelSleepTimer()
        if (minutes == null || minutes <= 0 || book == null) return
        val endsAt = elapsedRealtime() + TimeUnit.MINUTES.toMillis(minutes.toLong())
        mutableState.update { it.copy(sleepTimerEndsAt = endsAt) }
        sleepJob = scope.launch {
            // The clock is checked now and then (instead of one long wait) so a sleeping phone cannot stretch the time.
            while (true) {
                val remaining = endsAt - elapsedRealtime()
                if (remaining <= 0) break
                delay(minOf(remaining, sleepTimerCheckMs))
            }
            mutableState.update { it.copy(sleepTimerEndsAt = null) }
            resumeAfterFocusLoss = false
            pauseInternal(abandonFocus = true)
        }
    }

    override suspend fun chapters(): List<Chapter> {
        val active = session ?: return emptyList()
        return try {
            active.chapters()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            emptyList()
        }
    }

    override suspend fun search(query: String, onProgress: (done: Int, total: Int) -> Unit): List<SearchHit> {
        val active = session ?: return emptyList()
        return searcher.search(active, query, onProgress)
    }

    override fun setSpeechRate(rate: Float) {
        settings.speechRate = rate
        speaker.setSpeechRate(rate)
        mutableState.update { it.copy(speechRate = rate) }
        restartIfPlaying()
    }

    override fun setLanguage(languageTag: String) {
        val current = book ?: return
        if (mutableState.value.languageTag == languageTag) return
        scope.launch {
            repository.setLanguage(current.id, languageTag)
            book = current.copy(language = languageTag)
            applyLanguage(languageTag)
            resplitCurrentPage()
            restartIfPlaying()
        }
    }

    override fun setVoice(voiceName: String?) {
        val languageTag = mutableState.value.languageTag ?: return
        settings.setVoiceFor(languageTag, voiceName)
        applyLanguage(languageTag)
        restartIfPlaying()
    }

    override fun closeBook(bookId: String) {
        if (mutableState.value.bookId != bookId) return
        openJob?.cancel()
        navigationJob?.cancel()
        releaseBook()
        mutableState.value = PlaybackState(speechRate = settings.speechRate)
    }

    // ---- SpeakerListener (called on speech engine threads) ----

    override fun onStarted(id: String) {
        scope.launch { handleStarted(id) }
    }

    override fun onFinished(id: String) {
        scope.launch { handleFinished(id) }
    }

    override fun onFailed(id: String) {
        scope.launch { handleFailed(id) }
    }

    // ---- AudioFocusController.Listener ----

    override fun onFocusLost(canResumeLater: Boolean) {
        if (mutableState.value.status != PlaybackStatus.PLAYING) return
        pauseInternal(abandonFocus = !canResumeLater)
        resumeAfterFocusLoss = canResumeLater
    }

    override fun onFocusRegained() {
        if (!resumeAfterFocusLoss) return
        resumeAfterFocusLoss = false
        play()
    }

    // ---- loading ----

    private suspend fun loadBook(bookId: String) {
        releaseBook()
        loadedTextOptions = textOptions()
        mutableState.value = PlaybackState(
            status = PlaybackStatus.LOADING,
            bookId = bookId,
            speechRate = settings.speechRate,
        )
        val opened = try {
            repository.openBook(bookId)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            fail(R.string.error_open_failed)
            return
        }

        var adopted = false
        try {
            if (!speaker.initialize()) {
                fail(R.string.error_speech_unavailable)
                return
            }
            speaker.setSpeechRate(settings.speechRate)
            book = opened.book
            session = opened.session
            adopted = true
            applyLanguage(opened.book.language ?: defaultLanguageTag)
            showPage(opened.book.resumePageIndex, opened.book.resumeCharOffset)
        } finally {
            if (!adopted) opened.session.close()
        }
    }

    private fun applyLanguage(languageTag: String) {
        locale = Locale.forLanguageTag(languageTag)
        val preferred = settings.voiceFor(languageTag)
        val support = speaker.applyLanguage(languageTag, preferred)
        val voices = if (support == LanguageSupport.AVAILABLE) speaker.voicesFor(languageTag) else emptyList()
        mutableState.update {
            it.copy(
                languageTag = languageTag,
                languageSupport = support,
                voices = voices,
                voiceName = preferred?.takeIf { name -> voices.any { voice -> voice.name == name } },
            )
        }
    }

    /** Shows [pageIndex] with the sentence that contains [startOffset] selected. False if the page cannot be read. */
    private suspend fun showPage(pageIndex: Int, startOffset: Int): Boolean {
        val active = session ?: return false
        val current = book ?: return false
        val text = try {
            active.pageText(pageIndex)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            fail(R.string.error_open_failed)
            return false
        }
        sentences = splitter.split(text, locale)
        sentenceIndex = sentences.indexOfLast { it.start <= startOffset }.coerceAtLeast(0)
        val selected = sentences.getOrNull(sentenceIndex)
        mutableState.update {
            it.copy(
                status = if (it.status == PlaybackStatus.PLAYING) PlaybackStatus.PLAYING else PlaybackStatus.READY,
                bookName = current.displayName,
                pageIndex = pageIndex,
                pageCount = current.pageCount,
                pageText = text,
                totalChars = current.totalChars,
                sentenceStart = selected?.start ?: PlaybackState.NO_SENTENCE,
                sentenceEnd = selected?.end ?: PlaybackState.NO_SENTENCE,
                hasText = current.hasText,
                messageRes = null,
            )
        }
        persistPosition()
        prefetch(active, pageIndex + 1, current.pageCount)
        return true
    }

    /** Splits the page again, for example after the language changed, keeping the place. */
    private fun resplitCurrentPage() {
        val keepOffset = sentences.getOrNull(sentenceIndex)?.start ?: 0
        val text = mutableState.value.pageText
        sentences = splitter.split(text, locale)
        sentenceIndex = sentences.indexOfLast { it.start <= keepOffset }.coerceAtLeast(0)
        val selected = sentences.getOrNull(sentenceIndex)
        mutableState.update {
            it.copy(
                sentenceStart = selected?.start ?: PlaybackState.NO_SENTENCE,
                sentenceEnd = selected?.end ?: PlaybackState.NO_SENTENCE,
            )
        }
    }

    /** Reads the next page in the background so it is cached and the page turn is instant. */
    private fun prefetch(active: BookSession, pageIndex: Int, pageCount: Int) {
        if (pageIndex >= pageCount) return
        scope.launch {
            try {
                active.pageText(pageIndex)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // Only a head start; the page is read again when it is really needed.
            }
        }
    }

    // ---- speaking ----

    private fun speakFromCurrent() {
        runCounter++
        activeRun = runCounter
        val utterances = ArrayList<Utterance>()
        if (startSilenceMs > 0) {
            utterances.add(Utterance.Pause("$activeRun$ID_SEPARATOR$PAUSE_MARK$START_MARK", startSilenceMs))
        }
        for (index in sentenceIndex until sentences.size) {
            val sentence = sentences[index]
            val spoken = speechText(sentence.text)
            if (spoken.isBlank()) {
                // Nothing is left to say; the silence keeps the sentence in the sequence, so the reading goes on.
                utterances.add(Utterance.Pause(speechId(activeRun, index), emptySentencePauseMs))
            } else {
                utterances.add(Utterance.Speech(speechId(activeRun, index), spoken))
            }
            if (sentence.endsParagraph && index < sentences.lastIndex) {
                utterances.add(Utterance.Pause(pauseId(activeRun, index), paragraphPauseMs))
            }
        }
        speaker.speak(utterances)
    }

    private fun stopSpeech() {
        activeRun = NO_RUN
        speaker.stop()
    }

    private fun restartIfPlaying() {
        if (mutableState.value.status == PlaybackStatus.PLAYING && sentences.isNotEmpty()) speakFromCurrent()
    }

    private fun pauseInternal(abandonFocus: Boolean, @StringRes messageRes: Int? = null) {
        if (mutableState.value.status != PlaybackStatus.PLAYING) return
        navigationJob?.cancel()
        stopSpeech()
        unregisterNoisyReceiver()
        if (abandonFocus) focus.abandon()
        mutableState.update { it.copy(status = PlaybackStatus.READY, messageRes = messageRes) }
    }

    /** Moves [step] sentences; past either end of the page it moves to the neighbouring page instead. */
    private fun skipSentence(step: Int) {
        val status = mutableState.value.status
        if (book == null || (status != PlaybackStatus.READY && status != PlaybackStatus.PLAYING)) return
        val target = sentenceIndex + step
        if (target !in sentences.indices) {
            moveTo(mutableState.value.pageIndex + step, if (step < 0) Int.MAX_VALUE else 0)
            return
        }
        sentenceIndex = target
        val sentence = sentences[target]
        mutableState.update { it.copy(sentenceStart = sentence.start, sentenceEnd = sentence.end) }
        persistPosition()
        if (status == PlaybackStatus.PLAYING) speakFromCurrent()
    }

    /** Shows [pageIndex] with the sentence that contains [startOffset] selected (a huge offset selects the last one). */
    private fun moveTo(pageIndex: Int, startOffset: Int, startReading: Boolean = false) {
        val current = book ?: return
        if (pageIndex !in 0 until current.pageCount) return
        navigationJob?.cancel()
        navigationJob = scope.launch {
            val playing = mutableState.value.status == PlaybackStatus.PLAYING
            if (playing) stopSpeech()
            if (!showPage(pageIndex, startOffset)) return@launch
            if (!playing) {
                if (startReading) play()
                return@launch
            }
            if (sentences.isEmpty()) {
                continueToNextPage()
            } else if (mutableState.value.status == PlaybackStatus.PLAYING) {
                speakFromCurrent()
            }
        }
    }

    /** Moves forward to the next page that has something to read and reads it; ends the book after the last page. */
    private suspend fun continueToNextPage() {
        val lastPage = (book?.pageCount ?: 0) - 1
        var page = mutableState.value.pageIndex
        while (mutableState.value.status == PlaybackStatus.PLAYING) {
            if (page >= lastPage) {
                finishBook()
                return
            }
            page++
            if (!showPage(page, 0)) return
            if (sentences.isNotEmpty()) {
                if (mutableState.value.status == PlaybackStatus.PLAYING) speakFromCurrent()
                return
            }
        }
    }

    private fun finishBook() {
        cancelSleepTimer()
        pauseInternal(abandonFocus = true)
        mutableState.update { it.copy(sessionActive = false) }
        // The mark stays until the user takes it off by hand, even if they listen to the book again.
        book?.let { finished -> scope.launch { repository.setFinished(finished.id, true) } }
    }

    // ---- speech progress ----

    private fun handleStarted(id: String) {
        val (run, index) = parseSpeechId(id) ?: return
        if (run != activeRun) return
        val sentence = sentences.getOrNull(index) ?: return
        sentenceIndex = index
        measuredRun = run
        measuredIndex = index
        measuredStartedAt = elapsedRealtime()
        mutableState.update { it.copy(sentenceStart = sentence.start, sentenceEnd = sentence.end) }
        persistPosition()
    }

    private fun handleFinished(id: String) {
        val (run, index) = parseSpeechId(id) ?: return
        if (run != activeRun) return
        recordSpeed(run, index)
        if (index != sentences.lastIndex) return
        if (mutableState.value.status != PlaybackStatus.PLAYING) return
        navigationJob?.cancel()
        navigationJob = scope.launch { continueToNextPage() }
    }

    /** A sentence that was read from its start to its end tells how fast the voice reads. */
    private fun recordSpeed(run: Int, index: Int) {
        if (run != measuredRun || index != measuredIndex) return
        measuredRun = NO_RUN
        val sentence = sentences.getOrNull(index) ?: return
        readingTime.record(
            languageTag = mutableState.value.languageTag,
            chars = sentence.text.length,
            durationMs = elapsedRealtime() - measuredStartedAt,
            speechRate = settings.speechRate,
        )
    }

    private fun handleFailed(id: String) {
        // A pause that could not be played only loses the silence, never the reading.
        if (id.substringAfter(ID_SEPARATOR).startsWith(PAUSE_MARK)) return
        val run = id.substringBefore(ID_SEPARATOR).toIntOrNull() ?: return
        if (run != activeRun) return
        pauseInternal(abandonFocus = true, messageRes = R.string.error_speech_failed)
    }

    // ---- housekeeping ----

    /** Saves the place; the writes are chained so they reach the database in order. */
    private fun persistPosition() {
        val current = book ?: return
        val pageIndex = mutableState.value.pageIndex
        val offset = sentences.getOrNull(sentenceIndex)?.start ?: 0
        val previous = saveJob
        saveJob = scope.launch {
            previous?.join()
            repository.savePosition(current.id, pageIndex, offset)
        }
    }

    private fun fail(@StringRes messageRes: Int) {
        cancelSleepTimer()
        stopSpeech()
        unregisterNoisyReceiver()
        focus.abandon()
        mutableState.update {
            it.copy(status = PlaybackStatus.FAILED, messageRes = messageRes, sessionActive = false)
        }
    }

    private fun cancelSleepTimer() {
        sleepJob?.cancel()
        sleepJob = null
        mutableState.update { it.copy(sleepTimerEndsAt = null) }
    }

    private fun releaseBook() {
        cancelSleepTimer()
        stopSpeech()
        unregisterNoisyReceiver()
        focus.abandon()
        session?.close()
        session = null
        book = null
        sentences = emptyList()
        sentenceIndex = 0
        resumeAfterFocusLoss = false
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        ContextCompat.registerReceiver(
            appContext,
            noisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        noisyReceiverRegistered = true
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        appContext.unregisterReceiver(noisyReceiver)
        noisyReceiverRegistered = false
    }

    // ---- utterance ids: "<run>:<sentence index>" for speech, "<run>:p<sentence index>" for a pause ----

    private fun speechId(run: Int, index: Int) = "$run$ID_SEPARATOR$index"

    private fun pauseId(run: Int, index: Int) = "$run$ID_SEPARATOR$PAUSE_MARK$index"

    /** Run and sentence index of a speech id; null for the id of a pause or an unknown id. */
    private fun parseSpeechId(id: String): Pair<Int, Int>? {
        val parts = id.split(ID_SEPARATOR)
        if (parts.size != 2) return null
        val run = parts[0].toIntOrNull() ?: return null
        val index = parts[1].toIntOrNull() ?: return null
        return run to index
    }

    private companion object {
        const val NO_RUN = -1
        const val NO_INDEX = -1
        const val ID_SEPARATOR = ":"
        const val PAUSE_MARK = "p"
        const val START_MARK = "start"
    }
}
