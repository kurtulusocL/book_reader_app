package com.kurtulusocl.bookreader.speech

/**
 * Estimates how long the rest of a book takes to read aloud.
 *
 * The speed of the voice is measured while the user listens: every sentence that was read from its start to its end
 * is one measurement, and the measurements of a language are averaged into one stored speed (characters per second at
 * the normal speech rate). Until there is a measurement, [defaultCharsPerSecond] is used.
 *
 * @param minSampleChars a sentence shorter than this is not measured, because short ones are dominated by the start-up time.
 * @param minSampleMs a sentence that took less than this is not measured.
 * @param smoothingPercent how far one measurement moves the stored speed, in percent.
 * @param minCharsPerSecond speeds below this are taken for a faulty measurement and ignored.
 * @param maxCharsPerSecond speeds above this are taken for a faulty measurement and ignored.
 */
class ReadingTimeEstimator(
    private val settings: PlaybackSettings,
    private val defaultCharsPerSecond: Float,
    private val minSampleChars: Int,
    private val minSampleMs: Long,
    private val smoothingPercent: Int,
    private val minCharsPerSecond: Float,
    private val maxCharsPerSecond: Float,
) {

    /** Milliseconds needed to read [remainingChars] characters in the language at the speed the user chose. */
    fun remainingMillis(remainingChars: Long, languageTag: String?, speechRate: Float = settings.speechRate): Long {
        if (remainingChars <= 0) return 0
        val normalSpeed = languageTag?.let(settings::charsPerSecondFor) ?: defaultCharsPerSecond
        val charsPerSecond = normalSpeed * speechRate.coerceAtLeast(MIN_SPEECH_RATE)
        return (remainingChars * MILLIS_PER_SECOND / charsPerSecond).toLong()
    }

    /** Takes in one measurement: a sentence of [chars] characters that took [durationMs] at [speechRate]. */
    fun record(languageTag: String?, chars: Int, durationMs: Long, speechRate: Float) {
        if (languageTag == null || chars < minSampleChars || durationMs < minSampleMs || speechRate < MIN_SPEECH_RATE) return
        val measured = chars * MILLIS_PER_SECOND / durationMs / speechRate
        if (measured < minCharsPerSecond || measured > maxCharsPerSecond) return
        val stored = settings.charsPerSecondFor(languageTag)
        val updated = if (stored == null) measured else stored + (measured - stored) * smoothingPercent / PERCENT
        settings.setCharsPerSecondFor(languageTag, updated)
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1000f
        const val PERCENT = 100f
        const val MIN_SPEECH_RATE = 0.1f
    }
}
