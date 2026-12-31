package com.kurtulusocl.bookreader.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.kurtulusocl.bookreader.BookReaderApplication

/** Receives the buttons of the widget (play or pause, previous, next) and hands them to [PlayerWidgetCommands]. */
class PlayerWidgetCommandReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val command = PlayerWidgetCommand.fromAction(intent.action) ?: return
        // Loading the book can take a moment; the process is kept alive until the command is done.
        val pending = goAsync()
        (context.applicationContext as BookReaderApplication).container.widgetCommands.run(command) { pending.finish() }
    }
}
