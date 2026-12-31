package com.kurtulusocl.bookreader.text

/**
 * An entry of a book's table of contents.
 *
 * @property level nesting depth, 0 for a top level chapter.
 * @property pageIndex zero-based page where the chapter starts.
 */
data class Chapter(
    val title: String,
    val pageIndex: Int,
    val level: Int,
)
