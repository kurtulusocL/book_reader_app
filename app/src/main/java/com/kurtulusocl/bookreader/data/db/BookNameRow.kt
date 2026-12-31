package com.kurtulusocl.bookreader.data.db

/** The id and the name of a book; enough to tell books apart without reading everything about them. */
data class BookNameRow(
    val id: String,
    val displayName: String,
)
