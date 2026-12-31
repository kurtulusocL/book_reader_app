package com.kurtulusocl.bookreader.text

import android.graphics.Bitmap
import java.io.Closeable

/**
 * An opened book (a PDF, an EPUB or a text file) whose text is read page by page. Keep it open while
 * the book is being used and close it afterwards, because opening a book can be expensive.
 */
interface BookSession : Closeable {

    /** Total number of pages. */
    val pageCount: Int

    /** True when the book has extractable text, false for example for scanned (image only) PDFs. */
    suspend fun hasText(): Boolean

    /** Cleaned text of the zero-based [pageIndex]; empty when the page has no text. */
    suspend fun pageText(pageIndex: Int): String

    /** The table of contents of the book; empty when it has none. */
    suspend fun chapters(): List<Chapter>

    /** The author named by the book itself; null when it names none or the format has no such field. */
    suspend fun author(): String?

    /**
     * A picture for the cover, whose longer edge is at most [maxEdgePx] pixels; null when the book has none.
     * The caller owns the bitmap.
     */
    suspend fun cover(maxEdgePx: Int): Bitmap?

    /** Number of characters in the whole book, counted as the book stores them; used only for estimates. */
    suspend fun totalChars(): Long
}
