package com.kurtulusocl.bookreader.playback

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log

/**
 * Plays silence, round and round, from the app itself.
 *
 * The book is read aloud by the speech engine, which is another app, so the system sees that app as the one playing
 * sound and gives the headset buttons to its media session, which does not exist. Older Android versions (8.x)
 * choose the session for the buttons by who played sound last. Playing silence here makes this app one of those.
 *
 * @param sampleRateHz quality of the silence; as low as possible, nothing is heard.
 * @param loopMs length of the silent clip that is repeated.
 */
class SilentAudioPlayer(
    private val sampleRateHz: Int,
    private val loopMs: Int,
) {

    private var track: AudioTrack? = null

    /** Starts the silence; does nothing if it already plays. Failing to start is not a problem for the reading itself. */
    fun start() {
        if (track != null) return
        val frames = sampleRateHz * loopMs / MILLIS_PER_SECOND
        try {
            val created = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRateHz)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(frames * BYTES_PER_FRAME)
                .build()
            created.write(ShortArray(frames), 0, frames)
            created.setLoopPoints(0, frames, LOOP_FOREVER)
            created.play()
            track = created
        } catch (error: IllegalStateException) {
            Log.w(TAG, "The silent audio could not be started", error)
        } catch (error: UnsupportedOperationException) {
            Log.w(TAG, "The silent audio could not be started", error)
        } catch (error: IllegalArgumentException) {
            Log.w(TAG, "The silent audio could not be started", error)
        }
    }

    /** Starts the silence anew. Being the last one to start playing is what makes this app the one the system hands the buttons to. */
    fun restart() {
        stop()
        start()
    }

    fun stop() {
        val current = track ?: return
        track = null
        try {
            current.stop()
        } catch (error: IllegalStateException) {
            // Already stopped; releasing is all that is left.
        }
        current.release()
    }

    private companion object {
        const val TAG = "SilentAudioPlayer"
        const val MILLIS_PER_SECOND = 1000
        const val BYTES_PER_FRAME = 2
        const val LOOP_FOREVER = -1
    }
}
