package com.kurtulusocl.bookreader.widget

import android.content.Context
import android.util.Log
import android.widget.Toast
import com.kurtulusocl.bookreader.data.BookRepository
import com.kurtulusocl.bookreader.playback.PlaybackService
import com.kurtulusocl.bookreader.speech.PlaybackController
import com.kurtulusocl.bookreader.speech.PlaybackStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Carries out the buttons of the widget. When no book is loaded (the app was closed), the book the user listened to
 * last is loaded first, at the place where the user stopped. "Next" and "previous" move by sentence, like the buttons
 * of the notification.
 *
 * @param loadTimeoutMs how long a command waits for the book to load before it gives up.
 * @param scope runs on the main thread, because the playback must be called there.
 */
class PlayerWidgetCommands(
    context: Context,
    private val playback: PlaybackController,
    private val repository: BookRepository,
    private val loadTimeoutMs: Long,
    private val scope: CoroutineScope,
) {

    private val appContext = context.applicationContext

    /** Carries out [command]; [onDone] is called when it is finished or has given up. */
    fun run(command: PlayerWidgetCommand, onDone: () -> Unit) {
        scope.launch {
            try {
                execute(command)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // A button of a widget must never crash the app; the user can press it again.
                Log.w(TAG, "The widget command $command failed", error)
            } finally {
                onDone()
            }
        }
    }

    private suspend fun execute(command: PlayerWidgetCommand) {
        when (command) {
            PlayerWidgetCommand.PLAY_PAUSE -> togglePlayback()
            PlayerWidgetCommand.PREVIOUS -> if (loadBook()) playback.previousSentence()
            PlayerWidgetCommand.NEXT -> if (loadBook()) playback.nextSentence()
        }
    }

    private suspend fun togglePlayback() {
        if (playback.state.value.status == PlaybackStatus.PLAYING) {
            playback.pause()
        } else if (loadBook()) {
            startReading()
        }
    }

    /** Starts reading and the service that keeps it going and shows the notification; tells the user if it cannot start. */
    private fun startReading() {
        if (!playback.play()) {
            playback.state.value.messageRes?.let { Toast.makeText(appContext, it, Toast.LENGTH_SHORT).show() }
            return
        }
        try {
            PlaybackService.start(appContext)
        } catch (error: IllegalStateException) {
            // The system refused to start the service from the background. The book is read as long as the app lives.
            Log.w(TAG, "The playback service could not be started", error)
        }
    }

    /** True when a book is loaded and ready to be read; loads the one listened to last when there is none. */
    private suspend fun loadBook(): Boolean {
        val current = playback.state.value
        if (current.status == PlaybackStatus.READY || current.status == PlaybackStatus.PLAYING) return true
        val bookId = current.bookId.takeIf { current.status == PlaybackStatus.LOADING }
            ?: repository.observeBooks().first().firstOrNull()?.id
            ?: return false
        playback.open(bookId)
        val settled = withTimeoutOrNull(loadTimeoutMs) {
            playback.state.first { it.bookId == bookId && it.status in SETTLED }
        }
        return settled != null && settled.status != PlaybackStatus.FAILED
    }

    private companion object {
        const val TAG = "PlayerWidgetCommands"

        /** The states a book that is being loaded ends up in. */
        val SETTLED = setOf(PlaybackStatus.READY, PlaybackStatus.PLAYING, PlaybackStatus.FAILED)
    }
}
