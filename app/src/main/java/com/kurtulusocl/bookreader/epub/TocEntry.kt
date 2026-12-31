package com.kurtulusocl.bookreader.epub

/** An entry of the table of contents as written in the EPUB: a title and the file (with an optional anchor) it points to. */
internal data class TocEntry(
    val title: String,
    val href: String,
    val level: Int,
)
