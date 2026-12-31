package com.kurtulusocl.bookreader.data

/**
 * A place in a book the user marked.
 *
 * @property charOffset character in the page where the marked sentence starts.
 * @property snippet the beginning of the marked sentence, to recognise the bookmark in a list.
 */
data class Bookmark(
    val id: Long,
    val pageIndex: Int,
    val charOffset: Int,
    val snippet: String,
    val createdAt: Long,
)
