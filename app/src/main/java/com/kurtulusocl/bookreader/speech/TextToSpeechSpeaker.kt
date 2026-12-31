package com.kurtulusocl.bookreader.speech

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.CompletableDeferred
import java.util.Locale

/** [Speaker] that uses the speech engine and the voices installed on the phone. */
class TextToSpeechSpeaker(context: Context) : Speaker {

    private val appContext = context.applicationContext
    private var engine: TextToSpeech? = null
    private var pending: CompletableDeferred<Boolean>? = null

    override var listener: SpeakerListener? = null

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            utteranceId?.let { listener?.onStarted(it) }
        }

        override fun onDone(utteranceId: String?) {
            utteranceId?.let { listener?.onFinished(it) }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            utteranceId?.let { listener?.onFailed(it) }
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            utteranceId?.let { listener?.onFailed(it) }
        }
    }

    override suspend fun initialize(): Boolean {
        if (engine != null) return true
        val deferred = pending ?: startInitialization()
        val success = deferred.await()
        if (!success && pending === deferred) pending = null
        return success
    }

    private fun startInitialization(): CompletableDeferred<Boolean> {
        val deferred = CompletableDeferred<Boolean>()
        pending = deferred
        var created: TextToSpeech? = null
        created = TextToSpeech(appContext) { status ->
            val instance = created
            if (status == TextToSpeech.SUCCESS && instance != null) {
                configure(instance)
                engine = instance
                deferred.complete(true)
            } else {
                instance?.shutdown()
                deferred.complete(false)
            }
        }
        return deferred
    }

    private fun configure(instance: TextToSpeech) {
        instance.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        instance.setOnUtteranceProgressListener(progressListener)
    }

    override fun applyLanguage(languageTag: String, preferredVoice: String?): LanguageSupport {
        val speech = engine ?: return LanguageSupport.NOT_SUPPORTED
        val support = when (speech.setLanguage(Locale.forLanguageTag(languageTag))) {
            TextToSpeech.LANG_MISSING_DATA -> LanguageSupport.MISSING_DATA
            TextToSpeech.LANG_NOT_SUPPORTED -> LanguageSupport.NOT_SUPPORTED
            else -> LanguageSupport.AVAILABLE
        }
        if (support == LanguageSupport.AVAILABLE) {
            val voices = installedVoices(speech, languageTag)
            val chosen = voices.firstOrNull { it.name == preferredVoice } ?: voices.firstOrNull()
            if (chosen != null) speech.setVoice(chosen)
        }
        return support
    }

    override fun voicesFor(languageTag: String): List<VoiceOption> {
        val speech = engine ?: return emptyList()
        return installedVoices(speech, languageTag).map { voice ->
            VoiceOption(
                name = voice.name,
                localeLabel = voice.locale.getDisplayCountry(Locale.getDefault())
                    .ifEmpty { voice.locale.toLanguageTag() },
                isOnline = voice.isNetworkConnectionRequired,
            )
        }
    }

    /** Offline voices come first (they work without a connection), then by quality. */
    private fun installedVoices(speech: TextToSpeech, languageTag: String): List<Voice> {
        // Some speech engines throw or return nothing when asked for their voices.
        val all: Set<Voice> = try {
            speech.voices
        } catch (error: Exception) {
            null
        } ?: return emptyList()
        return all
            .filter { voice ->
                voice.locale.language == languageTag &&
                    voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true
            }
            .sortedWith(
                compareBy<Voice> { it.isNetworkConnectionRequired }
                    .thenByDescending { it.quality }
                    .thenBy { it.name },
            )
    }

    override fun setSpeechRate(rate: Float) {
        engine?.setSpeechRate(rate)
    }

    override fun speak(utterances: List<Utterance>) {
        val speech = engine ?: return
        if (utterances.isEmpty()) {
            speech.stop()
            return
        }
        var queueMode = TextToSpeech.QUEUE_FLUSH
        for (utterance in utterances) {
            val result = when (utterance) {
                is Utterance.Speech -> speech.speak(utterance.text, queueMode, null, utterance.id)
                is Utterance.Pause -> speech.playSilentUtterance(utterance.durationMs, queueMode, utterance.id)
            }
            // Some engines cannot play silence; that only loses the pause, never the reading.
            if (result == TextToSpeech.ERROR && utterance is Utterance.Speech) {
                listener?.onFailed(utterance.id)
                return
            }
            queueMode = TextToSpeech.QUEUE_ADD
        }
    }

    override fun stop() {
        engine?.stop()
    }
}
