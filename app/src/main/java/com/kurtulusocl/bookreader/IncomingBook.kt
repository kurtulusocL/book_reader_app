package com.kurtulusocl.bookreader

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat

/** Something another app sent to this one. */
sealed interface Incoming {

    /** A book file ("Open with" or "Share"). */
    data class BookFile(val uri: Uri) : Incoming

    /** Text that was shared without a file, for example a passage selected in a browser. */
    data class SharedText(val text: String, val title: String?) : Incoming
}

/** Finds what another app sent in an intent: "Open with" (VIEW) or "Share" (SEND). */
object IncomingBook {

    /**
     * What the intent asks the app to take in. Null when it carries nothing: the launcher, a tap on the
     * notification, or a replay from the recent apps list.
     */
    fun of(intent: Intent?): Incoming? {
        if (intent == null) return null
        // Android replays the original intent when a task is restored from the recent apps list; its book was handled already.
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data?.let { Incoming.BookFile(it) }
            Intent.ACTION_SEND -> sent(intent)
            else -> null
        }
    }

    /** A shared file wins over shared text, because some apps send both. */
    private fun sent(intent: Intent): Incoming? {
        IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { return Incoming.BookFile(it) }
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.takeIf { it.isNotBlank() } ?: return null
        val title = intent.getStringExtra(Intent.EXTRA_SUBJECT) ?: intent.getStringExtra(Intent.EXTRA_TITLE)
        return Incoming.SharedText(text, title)
    }
}
