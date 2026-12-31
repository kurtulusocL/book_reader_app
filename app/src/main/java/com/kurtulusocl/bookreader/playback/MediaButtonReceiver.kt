package com.kurtulusocl.bookreader.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Receives the headset buttons the system sends to the app as a broadcast and passes them to [PlaybackService].
 *
 * Some phones (Huawei, for one) do not hand the buttons to the media session of a service but only to the
 * receiver an app has registered, so both ways are set up and the service treats them the same.
 */
class MediaButtonReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MEDIA_BUTTON) PlaybackService.forwardMediaButton(context, intent)
    }
}
