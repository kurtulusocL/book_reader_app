package com.kurtulusocl.bookreader.pdf

import android.graphics.Bitmap
import com.kurtulusocl.bookreader.text.BookSession
import com.kurtulusocl.bookreader.text.Chapter
import io.legere.pdfiumandroid.PdfDocument
import io.legere.pdfiumandroid.api.Bookmark
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * [BookSession] backed by an opened Pdfium [PdfDocument].
 *
 * Every call into the native library runs on [ioDispatcher] and is serialized with [close],
 * so the document is never closed while a page is being read.
 */
internal class PdfiumSession(
    private val document: PdfDocument,
    private val cleaner: PageTextCleaner,
    private val headerFooterRemover: RepeatedEdgeLineRemover?,
    private val footnoteRemover: FootnoteRemover?,
    private val minTextChars: Int,
    private val ioDispatcher: CoroutineDispatcher,
) : BookSession {

    private val lock = Any()
    private var closed = false
    private var cachedHasText: Boolean? = null

    private val recentPagesLimit = (headerFooterRemover?.neighbourRadius ?: 0) * 2 + RECENT_PAGES_EXTRA

    /** The tidied lines of recently read pages; a page is compared with its neighbours, which are read again and again. */
    private val recentLines = object : LinkedHashMap<Int, List<String>>(RECENT_PAGES_INITIAL, LOAD_FACTOR, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, List<String>>): Boolean =
            size > recentPagesLimit
    }

    override val pageCount: Int = document.getPageCount()

    override suspend fun hasText(): Boolean = withContext(ioDispatcher) {
        synchronized(lock) {
            cachedHasText ?: countAllCharacters().let { it >= minTextChars }.also { cachedHasText = it }
        }
    }

    override suspend fun pageText(pageIndex: Int): String = withContext(ioDispatcher) {
        synchronized(lock) {
            checkOpen()
            require(pageIndex in 0 until pageCount) { "Page $pageIndex is out of range 0..${pageCount - 1}" }
            var lines = linesOf(pageIndex)
            headerFooterRemover?.let { remover ->
                lines = remover.remove(lines, neighbourLines(pageIndex, remover.neighbourRadius))
            }
            footnoteRemover?.let { lines = it.remove(lines) }
            cleaner.paragraphs(lines)
        }
    }

    /** The author field of the PDF's document information; null when it is empty. */
    override suspend fun author(): String? = withContext(ioDispatcher) {
        synchronized(lock) {
            checkOpen()
            document.getDocumentMeta().author?.trim()?.ifEmpty { null }
        }
    }

    /** The first page, drawn small. */
    override suspend fun cover(maxEdgePx: Int): Bitmap? = withContext(ioDispatcher) {
        synchronized(lock) {
            checkOpen()
            if (pageCount <= 0) return@synchronized null
            val page = document.openPage(0) ?: return@synchronized null
            page.use { openedPage ->
                val width = openedPage.getPageWidthPoint()
                val height = openedPage.getPageHeightPoint()
                if (width <= 0 || height <= 0) return@use null
                val scale = maxEdgePx.toFloat() / maxOf(width, height)
                val bitmap = Bitmap.createBitmap(
                    (width * scale).roundToInt().coerceAtLeast(1),
                    (height * scale).roundToInt().coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888,
                )
                openedPage.renderPageBitmap(bitmap, 0, 0, bitmap.width, bitmap.height)
                bitmap
            }
        }
    }

    override suspend fun totalChars(): Long = withContext(ioDispatcher) {
        synchronized(lock) { countAllCharacters().toLong() }
    }

    /** The lines of the pages around [pageIndex], without it. Must be called with [lock] held. */
    private fun neighbourLines(pageIndex: Int, radius: Int): List<List<String>> =
        (maxOf(0, pageIndex - radius)..minOf(pageCount - 1, pageIndex + radius))
            .filter { it != pageIndex }
            .map(::linesOf)

    /** The tidied lines of a page. Must be called with [lock] held. */
    private fun linesOf(pageIndex: Int): List<String> =
        recentLines.getOrPut(pageIndex) { cleaner.lines(rawText(pageIndex)) }

    private fun rawText(pageIndex: Int): String {
        val page = document.openPage(pageIndex) ?: return ""
        return page.use { openedPage ->
            openedPage.openTextPage().use { textPage ->
                val characterCount = textPage.textPageCountChars()
                if (characterCount <= 0) "" else textPage.textPageGetText(0, characterCount).orEmpty()
            }
        }
    }

    override suspend fun chapters(): List<Chapter> = withContext(ioDispatcher) {
        synchronized(lock) {
            checkOpen()
            val result = ArrayList<Chapter>()
            try {
                collectChapters(document.getTableOfContents(), 0, result)
            } catch (error: Exception) {
                // A damaged outline only means there is no list of chapters.
                result.clear()
            }
            result
        }
    }

    private fun collectChapters(entries: List<Bookmark>, level: Int, into: MutableList<Chapter>) {
        for (entry in entries) {
            val title = entry.title.orEmpty().trim()
            val pageIndex = entry.pageIdx.toInt()
            if (title.isNotEmpty() && pageIndex in 0 until pageCount) {
                into += Chapter(title = title, pageIndex = pageIndex, level = level)
            }
            collectChapters(entry.children, level + 1, into)
        }
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            document.close()
        }
    }

    private fun countAllCharacters(): Int {
        checkOpen()
        return document.getPageCharCounts().sum()
    }

    private fun checkOpen() {
        check(!closed) { "The PDF session is closed" }
    }

    private companion object {
        const val RECENT_PAGES_INITIAL = 8
        const val LOAD_FACTOR = 0.75f

        /** The page being read and one more, on top of its neighbours on both sides. */
        const val RECENT_PAGES_EXTRA = 3
    }
}
