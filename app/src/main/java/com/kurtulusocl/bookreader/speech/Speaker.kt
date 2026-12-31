package com.kurtulusocl.bookreader.speech

/** Whether the device can speak a language. */
enum class LanguageSupport {
    AVAILABLE,

    /** The language is known but its voice data is not installed. */
    MISSING_DATA,

    NOT_SUPPORTED,
}

/**
 * A voice installed on the device.
 *
 * @property name identifier given by the speech engine.
 * @property localeLabel readable region of the voice, for example "Türkiye".
 * @property isOnline true if the voice needs an internet connection.
 */
data class VoiceOption(
    val name: String,
    val localeLabel: String,
    val isOnline: Boolean,
)

/** Something the speaker says or waits for. */
sealed interface Utterance {

    val id: String

    data class Speech(override val id: String, val text: String) : Utterance

    data class Pause(override val id: String, val durationMs: Long) : Utterance
}

/** Receives progress of the utterances. The calls may arrive on any thread. */
interface SpeakerListener {

    fun onStarted(id: String)

    fun onFinished(id: String)

    fun onFailed(id: String)
}

/** Turns text into speech. */
interface Speaker {

    var listener: SpeakerListener?

    /** Prepares the speech engine; false if the device has none. Safe to call again. */
    suspend fun initialize(): Boolean

    /**
     * Selects the language and a voice for it: [preferredVoice] if it is installed, otherwise the best
     * offline voice, falling back to the engine's default.
     */
    fun applyLanguage(languageTag: String, preferredVoice: String?): LanguageSupport

    /** Installed voices for the language, offline ones first and the best quality first. */
    fun voicesFor(languageTag: String): List<VoiceOption>

    /** 1.0 is the normal speed. */
    fun setSpeechRate(rate: Float)

    /** Replaces whatever is being spoken with [utterances], which are spoken one after the other. */
    fun speak(utterances: List<Utterance>)

    fun stop()
}
