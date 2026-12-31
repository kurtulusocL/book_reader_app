package com.kurtulusocl.bookreader.data

import android.database.sqlite.SQLiteConstraintException
import android.graphics.Bitmap
import com.kurtulusocl.bookreader.data.db.PageTextDao
import com.kurtulusocl.bookreader.data.db.PageTextEntity
import com.kurtulusocl.bookreader.text.BookSession
import com.kurtulusocl.bookreader.text.Chapter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A [BookSession] that answers from the text cache first. The PDF itself is opened only when a page
 * is not cached yet, and the extracted text is stored for next time. A book whose pages are all
 * cached never opens its PDF.
 *
 * @param openSource opens the real PDF; called at most once, and only when needed.
 */
class CachedBookSession(
    private val bookId: String,
    override val pageCount: Int,
    private val containsText: Boolean,
    private val cacheVersion: Int,
    private val cache: PageTextDao,
    private val openSource: suspend () -> BookSession,
) : BookSession {

    private val openMutex = Mutex()
    private val stateLock = Any()
    private var source: BookSession? = null
    private var closed = false

    override suspend fun hasText(): Boolean = containsText

    override suspend fun pageText(pageIndex: Int): String {
        require(pageIndex in 0 until pageCount) { "Page $pageIndex is out of range 0..${pageCount - 1}" }
        synchronized(stateLock) { check(!closed) { CLOSED_MESSAGE } }

        cache.find(bookId, pageIndex, cacheVersion)?.let { return it }

        val text = openedSource().pageText(pageIndex)
        try {
            cache.insert(PageTextEntity(bookId, pageIndex, cacheVersion, text))
        } catch (error: SQLiteConstraintException) {
            // The book was deleted while its page was being read; there is nothing to cache for it any more.
        }
        return text
    }

    override suspend fun chapters(): List<Chapter> {
        synchronized(stateLock) { check(!closed) { CLOSED_MESSAGE } }
        return openedSource().chapters()
    }

    override suspend fun author(): String? {
        synchronized(stateLock) { check(!closed) { CLOSED_MESSAGE } }
        return openedSource().author()
    }

    override suspend fun cover(maxEdgePx: Int): Bitmap? {
        synchronized(stateLock) { check(!closed) { CLOSED_MESSAGE } }
        return openedSource().cover(maxEdgePx)
    }

    override suspend fun totalChars(): Long {
        synchronized(stateLock) { check(!closed) { CLOSED_MESSAGE } }
        return openedSource().totalChars()
    }

    override fun close() {
        synchronized(stateLock) {
            closed = true
            source?.close()
            source = null
        }
    }

    private suspend fun openedSource(): BookSession = openMutex.withLock {
        synchronized(stateLock) {
            check(!closed) { CLOSED_MESSAGE }
            source
        }?.let { return@withLock it }

        val opened = openSource()
        synchronized(stateLock) {
            if (closed) {
                opened.close()
                throw IllegalStateException(CLOSED_MESSAGE)
            }
            source = opened
        }
        opened
    }

    private companion object {
        const val CLOSED_MESSAGE = "The PDF session is closed"
    }
}
