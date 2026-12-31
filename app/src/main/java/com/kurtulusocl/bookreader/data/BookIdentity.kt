package com.kurtulusocl.bookreader.data

/**
 * What a book file is called in the library and what kind of file it is.
 *
 * @property displayName the file name without its extension.
 */
data class BookIdentity(
    val displayName: String,
    val format: BookFormat,
)
