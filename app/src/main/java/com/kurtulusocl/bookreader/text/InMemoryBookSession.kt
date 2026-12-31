package com.kurtulusocl.bookreader.text

import android.graphics.Bitmap

/** A [BookSession] whose pages are already in memory; used for books that are read as a whole when opened. */
class InMemoryBookSession(
    private val pages: List<String>,
    private val chapters: List<Chapter>,
    private val author: String? = null,
    private val coverBytes: ByteArray? = null,
) : BookSession {

    override val pageCount: Int = pages.size

    override suspend fun hasText(): Boolean = pages.any { it.isNotBlank() }

    override suspend fun pageText(pageIndex: Int): String {
        require(pageIndex in pages.indices) { "Page $pageIndex is out of range 0..${pages.size - 1}" }
        return pages[pageIndex]
    }

    override suspend fun chapters(): List<Chapter> = chapters

    override suspend fun author(): String? = author

    override suspend fun cover(maxEdgePx: Int): Bitmap? = coverBytes?.let { CoverImages.decode(it, maxEdgePx) }

    override suspend fun totalChars(): Long = pages.sumOf { it.length.toLong() }

    override fun close() = Unit
}
