package com.kurtulusocl.bookreader.speech

import androidx.annotation.StringRes

enum class PlaybackStatus {
    /** No book is loaded. */
    IDLE,

    LOADING,

    /** A book is loaded and waiting; reading is paused. */
    READY,

    PLAYING,

    FAILED,
}

/**
 * Everything the screen, the notification and the lock screen need to know about listening.
 *
 * @property sentenceStart where the sentence being read (or to be read next) starts in [pageText]; [NO_SENTENCE] if none.
 * @property sentenceEnd character after the last one of that sentence.
 * @property totalChars number of characters in the whole book; 0 when not known.
 * @property voiceName voice the user picked for the language; null means automatic.
 * @property sessionActive true from the first play until the user stops; the notification exists while it is true.
 * @property sleepTimerEndsAt when the sleep timer pauses the reading, in [android.os.SystemClock.elapsedRealtime] time; null if no timer is set.
 */
data class PlaybackState(
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val bookId: String? = null,
    val bookName: String = "",
    val pageIndex: Int = 0,
    val pageCount: Int = 0,
    val pageText: String = "",
    val totalChars: Int = 0,
    val sentenceStart: Int = NO_SENTENCE,
    val sentenceEnd: Int = NO_SENTENCE,
    val hasText: Boolean = true,
    val speechRate: Float = 1f,
    val languageTag: String? = null,
    val languageSupport: LanguageSupport = LanguageSupport.AVAILABLE,
    val voices: List<VoiceOption> = emptyList(),
    val voiceName: String? = null,
    val sessionActive: Boolean = false,
    val sleepTimerEndsAt: Long? = null,
    @StringRes val messageRes: Int? = null,
) {
    companion object {
        const val NO_SENTENCE = -1
    }
}
