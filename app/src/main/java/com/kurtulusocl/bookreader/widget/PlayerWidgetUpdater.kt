package com.kurtulusocl.bookreader.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.kurtulusocl.bookreader.data.BookRepository
import com.kurtulusocl.bookreader.speech.PlaybackController
import com.kurtulusocl.bookreader.speech.PlaybackStatus
import com.kurtulusocl.bookreader.text.CoverImages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Keeps the widgets on the home screen up to date. While it runs it redraws them whenever what they show changes:
 * the book on show (the one that is loaded, or else the one listened to last), its page, its cover, or whether it is
 * being read. It runs only while a widget exists, and only while the app's process lives; after the process is gone the
 * widgets keep the picture they had until the app runs again.
 *
 * @param coverMaxEdgePx the longer edge, in pixels, of the cover that is handed to the widget.
 * @param scope must not be the main thread's, because reading the cover file is done here.
 */
class PlayerWidgetUpdater(
    context: Context,
    private val playback: PlaybackController,
    private val repository: BookRepository,
    private val views: PlayerWidgetViews,
    private val coverMaxEdgePx: Int,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    private val appContext = context.applicationContext
    private val manager = AppWidgetManager.getInstance(appContext)
    private val component = ComponentName(appContext, PlayerWidgetProvider::class.java)

    private var job: Job? = null

    /** The cover that was decoded last, and which file it came from; the cover is not read again for every page. */
    private var cachedCover: Pair<String, Bitmap?>? = null

    /** Starts redrawing the widgets whenever something changes; does nothing if it already does. */
    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            models()
                .catch { error -> Log.w(TAG, "The widget stopped following the playback", error) }
                .collect { model -> draw(model) }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    /** Redraws the widgets once with what is true now; [onDone] is called afterwards. */
    fun refresh(onDone: () -> Unit = {}) {
        scope.launch {
            try {
                draw(models().first())
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "The widget could not be redrawn", error)
            } finally {
                onDone()
            }
        }
    }

    private suspend fun draw(model: PlayerWidgetModel) {
        if (!PlayerWidgetProvider.isInUse(appContext)) return
        manager.updateAppWidget(component, views.build(model, coverOf(model)))
    }

    private suspend fun coverOf(model: PlayerWidgetModel): Bitmap? {
        val bookId = model.bookId ?: return null
        if (!model.hasCover) return null
        val file = repository.coverFile(bookId)
        val key = "$bookId:${file.lastModified()}"
        cachedCover?.takeIf { it.first == key }?.let { return it.second }
        val bitmap = withContext(ioDispatcher) {
            if (file.exists()) CoverImages.decode(file.readBytes(), coverMaxEdgePx) else null
        }
        cachedCover = key to bitmap
        return bitmap
    }

    // ---- what the widget shows ----

    /** The book that is loaded for reading, with where it is; the sentence being read does not count. */
    private data class Loaded(val bookId: String, val title: String, val pageIndex: Int, val pageCount: Int, val playing: Boolean)

    /** What the widget needs to know about a book of the library. */
    private data class Shelved(val id: String, val title: String, val pageIndex: Int, val pageCount: Int, val hasCover: Boolean)

    private fun models(): Flow<PlayerWidgetModel> =
        combine(loadedBook(), shelf(), ::modelOf).distinctUntilChanged()

    private fun loadedBook(): Flow<Loaded?> =
        playback.state.map { state ->
            val bookId = state.bookId
            val ready = state.status == PlaybackStatus.READY || state.status == PlaybackStatus.PLAYING
            if (bookId != null && ready) {
                Loaded(bookId, state.bookName, state.pageIndex, state.pageCount, state.status == PlaybackStatus.PLAYING)
            } else {
                null
            }
        }.distinctUntilChanged()

    /** The books, the one listened to last first; only what changes the widget, so a new sentence does not redraw it. */
    private fun shelf(): Flow<List<Shelved>> =
        repository.observeBooks().map { books ->
            books.map { Shelved(it.id, it.displayName, it.resumePageIndex, it.pageCount, it.hasCover) }
        }.distinctUntilChanged()

    private fun modelOf(loaded: Loaded?, shelf: List<Shelved>): PlayerWidgetModel {
        val loadedShelved = loaded?.let { book -> shelf.firstOrNull { it.id == book.bookId } }
        val latest = shelf.firstOrNull()
        return when {
            loaded != null && loadedShelved != null -> PlayerWidgetModel(
                bookId = loaded.bookId,
                title = loaded.title.ifEmpty { loadedShelved.title },
                pageIndex = loaded.pageIndex,
                pageCount = loaded.pageCount,
                hasCover = loadedShelved.hasCover,
                playing = loaded.playing,
            )
            latest != null -> PlayerWidgetModel(
                bookId = latest.id,
                title = latest.title,
                pageIndex = latest.pageIndex,
                pageCount = latest.pageCount,
                hasCover = latest.hasCover,
                playing = false,
            )
            else -> PlayerWidgetModel.EMPTY
        }
    }

    private companion object {
        const val TAG = "PlayerWidgetUpdater"
    }
}
