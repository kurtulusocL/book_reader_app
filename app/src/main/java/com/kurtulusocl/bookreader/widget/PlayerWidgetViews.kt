package com.kurtulusocl.bookreader.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews
import com.kurtulusocl.bookreader.MainActivity
import com.kurtulusocl.bookreader.R

/**
 * Builds what the widget looks like for a [PlayerWidgetModel]. A tap on the cover or the title opens the app (on the
 * book that is being read, if one is); the library button always opens the library.
 */
class PlayerWidgetViews(context: Context) {

    private val appContext = context.applicationContext

    fun build(model: PlayerWidgetModel, cover: Bitmap?): RemoteViews {
        val views = RemoteViews(appContext.packageName, R.layout.widget_player)
        val hasBook = model.bookId != null
        if (hasBook) {
            views.setTextViewText(R.id.widget_title, model.title)
            views.setTextViewText(R.id.widget_subtitle, appContext.getString(R.string.page_label, model.pageIndex + 1, model.pageCount))
        } else {
            views.setTextViewText(R.id.widget_title, appContext.getString(R.string.widget_empty_title))
            views.setTextViewText(R.id.widget_subtitle, appContext.getString(R.string.widget_empty_hint))
        }
        if (cover != null) {
            views.setImageViewBitmap(R.id.widget_cover, cover)
        } else {
            views.setImageViewResource(R.id.widget_cover, R.drawable.widget_cover_placeholder)
        }
        views.setImageViewResource(R.id.widget_play_pause, if (model.playing) R.drawable.ic_pause else R.drawable.ic_play)
        views.setContentDescription(
            R.id.widget_play_pause,
            appContext.getString(if (model.playing) R.string.action_pause else R.string.action_play),
        )
        // Without a book there is nothing to play, so only the library button is left.
        val controlsVisibility = if (hasBook) View.VISIBLE else View.GONE
        views.setViewVisibility(R.id.widget_previous, controlsVisibility)
        views.setViewVisibility(R.id.widget_play_pause, controlsVisibility)
        views.setViewVisibility(R.id.widget_next, controlsVisibility)

        views.setOnClickPendingIntent(R.id.widget_previous, commandIntent(PlayerWidgetCommand.PREVIOUS))
        views.setOnClickPendingIntent(R.id.widget_play_pause, commandIntent(PlayerWidgetCommand.PLAY_PAUSE))
        views.setOnClickPendingIntent(R.id.widget_next, commandIntent(PlayerWidgetCommand.NEXT))
        views.setOnClickPendingIntent(R.id.widget_library, libraryIntent())
        views.setOnClickPendingIntent(R.id.widget_root, if (hasBook) openAppIntent() else libraryIntent())
        return views
    }

    private fun commandIntent(command: PlayerWidgetCommand): PendingIntent =
        PendingIntent.getBroadcast(
            appContext,
            command.ordinal,
            Intent(appContext, PlayerWidgetCommandReceiver::class.java).setAction(command.action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun openAppIntent(): PendingIntent =
        activityIntent(REQUEST_OPEN_APP, Intent(appContext, MainActivity::class.java))

    private fun libraryIntent(): PendingIntent =
        activityIntent(
            REQUEST_OPEN_LIBRARY,
            Intent(appContext, MainActivity::class.java).setAction(MainActivity.ACTION_SHOW_LIBRARY),
        )

    private fun activityIntent(requestCode: Int, intent: Intent): PendingIntent =
        PendingIntent.getActivity(
            appContext,
            requestCode,
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private companion object {
        /** Request codes that differ from the ones of the commands (their positions in [PlayerWidgetCommand]). */
        val REQUEST_OPEN_APP = PlayerWidgetCommand.entries.size
        val REQUEST_OPEN_LIBRARY = PlayerWidgetCommand.entries.size + 1
    }
}
