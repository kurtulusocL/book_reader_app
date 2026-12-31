package com.kurtulusocl.bookreader.speech

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/**
 * Asks Android for the right to play sound, so the book pauses for a phone call or another player,
 * and can continue afterwards. Callbacks arrive on the main thread.
 */
class AudioFocusController(
    context: Context,
    private val listener: Listener,
) {

    interface Listener {

        /** [canResumeLater] is true for a short interruption such as a call; focus will come back. */
        fun onFocusLost(canResumeLater: Boolean)

        fun onFocusRegained()
    }

    private val audioManager = context.applicationContext.getSystemService(AudioManager::class.java)

    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        .setOnAudioFocusChangeListener(
            AudioManager.OnAudioFocusChangeListener { change -> handle(change) },
            Handler(Looper.getMainLooper()),
        )
        .build()

    /** True if the focus was granted. */
    fun request(): Boolean =
        audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED

    fun abandon() {
        audioManager.abandonAudioFocusRequest(request)
    }

    private fun handle(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> listener.onFocusRegained()
            AudioManager.AUDIOFOCUS_LOSS -> listener.onFocusLost(canResumeLater = false)
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK,
            -> listener.onFocusLost(canResumeLater = true)
        }
    }
}
