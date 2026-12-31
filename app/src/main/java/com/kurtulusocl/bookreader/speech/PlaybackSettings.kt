package com.kurtulusocl.bookreader.speech

import android.content.Context
import androidx.core.content.edit
import com.kurtulusocl.bookreader.R

/** What the user chose for listening: the speech speed and, per language, the voice. */
interface PlaybackSettings {

    /** 1.0 is the normal speed. */
    var speechRate: Float

    /** The voice the user picked for the language, or null for automatic. */
    fun voiceFor(languageTag: String): String?

    fun setVoiceFor(languageTag: String, voiceName: String?)

    /** How many characters per second the voice of the language reads at the normal speed, as measured; null if never measured. */
    fun charsPerSecondFor(languageTag: String): Float?

    fun setCharsPerSecondFor(languageTag: String, charsPerSecond: Float)
}

/** [PlaybackSettings] stored in the app's private preferences. */
class SharedPreferencesPlaybackSettings(context: Context) : PlaybackSettings {

    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(
        appContext.getString(R.string.settings_file_name),
        Context.MODE_PRIVATE,
    )
    private val defaultRate = appContext.resources.getInteger(R.integer.speech_rate_default_percent) / PERCENT

    override var speechRate: Float
        get() = preferences.getFloat(KEY_RATE, defaultRate)
        set(value) = preferences.edit { putFloat(KEY_RATE, value) }

    override fun voiceFor(languageTag: String): String? = preferences.getString(voiceKey(languageTag), null)

    override fun setVoiceFor(languageTag: String, voiceName: String?) {
        preferences.edit {
            if (voiceName == null) remove(voiceKey(languageTag)) else putString(voiceKey(languageTag), voiceName)
        }
    }

    override fun charsPerSecondFor(languageTag: String): Float? =
        preferences.getFloat(speedKey(languageTag), NO_SPEED).takeIf { it > NO_SPEED }

    override fun setCharsPerSecondFor(languageTag: String, charsPerSecond: Float) {
        preferences.edit { putFloat(speedKey(languageTag), charsPerSecond) }
    }

    private fun speedKey(languageTag: String) = "$KEY_SPEED_PREFIX$languageTag"

    private fun voiceKey(languageTag: String) = "$KEY_VOICE_PREFIX$languageTag"

    private companion object {
        const val KEY_RATE = "speech_rate"
        const val KEY_VOICE_PREFIX = "voice_"
        const val KEY_SPEED_PREFIX = "chars_per_second_"
        const val NO_SPEED = 0f
        const val PERCENT = 100f
    }
}
