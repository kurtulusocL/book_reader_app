package com.kurtulusocl.bookreader.ui.reader

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech

/** Opens the phone's own screens for installing voices and changing speech settings. */
object SpeechIntents {

    private const val ACTION_TTS_SETTINGS = "com.android.settings.TTS_SETTINGS"

    fun installVoiceData(context: Context) {
        open(context, Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
    }

    fun openSpeechSettings(context: Context) {
        open(context, Intent(ACTION_TTS_SETTINGS))
    }

    private fun open(context: Context, intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (error: ActivityNotFoundException) {
            // This phone has no such screen; nothing else can be done.
        }
    }
}
