package com.kurtulusocl.bookreader.text

import android.graphics.Bitmap

/** A [BookSession] that passes the text of every page of [inner] through [transform]; closing it closes [inner]. */
class FilteringBookSession(
    private val inner: BookSession,
    private val transform: (String) -> String,
) : BookSession {

    override val pageCount: Int get() = inner.pageCount

    override suspend fun hasText(): Boolean = inner.hasText()

    override suspend fun pageText(pageIndex: Int): String = transform(inner.pageText(pageIndex))

    override suspend fun chapters(): List<Chapter> = inner.chapters()

    override suspend fun author(): String? = inner.author()

    override suspend fun cover(maxEdgePx: Int): Bitmap? = inner.cover(maxEdgePx)

    override suspend fun totalChars(): Long = inner.totalChars()

    override fun close() = inner.close()
}
