package com.kurtulusocl.bookreader.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import com.kurtulusocl.bookreader.BookReaderApplication

/**
 * The home screen widget. The system tells it when the first widget is put on the home screen, when one is removed
 * and when a widget has to be drawn; the drawing itself is done by [PlayerWidgetUpdater].
 */
class PlayerWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        updater(context).start()
    }

    override fun onDisabled(context: Context) {
        updater(context).stop()
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // The process may be started just for this; it is kept alive until the widget is drawn.
        val pending = goAsync()
        updater(context).refresh { pending.finish() }
    }

    private fun updater(context: Context): PlayerWidgetUpdater =
        (context.applicationContext as BookReaderApplication).container.widgetUpdater

    companion object {

        /** Whether at least one widget of the app is on a home screen. */
        fun isInUse(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            return manager.getAppWidgetIds(ComponentName(context, PlayerWidgetProvider::class.java)).isNotEmpty()
        }
    }
}
