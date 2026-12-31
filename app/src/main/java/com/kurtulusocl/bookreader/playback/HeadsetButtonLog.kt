package com.kurtulusocl.bookreader.playback

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import android.view.KeyEvent
import com.kurtulusocl.bookreader.R

/**
 * Writes what happens to the headset buttons to the system log, to find out why a phone or a headset behaves
 * differently. It says nothing about the brand: it only reports what reached the app.
 *
 * It writes only in a debug build and only if config.xml allows it; [write] does not even build the text otherwise.
 */
class HeadsetButtonLog private constructor(
    private val tag: String,
    private val enabled: Boolean,
) {

    fun write(message: () -> String) {
        if (enabled) Log.d(tag, message())
    }

    /** Writes a headset button the app received, with the headset it came from. */
    fun key(label: String, event: KeyEvent?) {
        write {
            if (event == null) {
                "$label: no key event"
            } else {
                "$label: ${KeyEvent.keyCodeToString(event.keyCode)} action=${event.action} repeat=${event.repeatCount} " +
                    "source=0x${Integer.toHexString(event.source)} device=${event.device?.name}"
            }
        }
    }

    companion object {
        fun create(context: Context): HeadsetButtonLog {
            val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            val allowed = context.resources.getBoolean(R.bool.headset_log_enabled)
            return HeadsetButtonLog(context.getString(R.string.headset_log_tag), allowed && debuggable)
        }
    }
}
