package com.kurtulusocl.bookreader.data

/**
 * A book in the library.
 *
 * @property format kind of file the book was made from.
 * @property resumePageIndex zero-based page where reading continues (0 if the book was never read).
 * @property resumeCharOffset character in that page where the last sentence started.
 * @property language language tag of the book's text (for example "tr"); null if it could not be told.
 * @property finished true once the book was read to its end or the user marked it as finished.
 * @property author author named by the book itself; null if it names none.
 * @property hasCover true when the book has a cover picture, see [BookRepository.coverFile].
 * @property totalChars number of characters in the whole book; 0 when it is not known yet.
 */
data class Book(
    val id: String,
    val displayName: String,
    val format: BookFormat,
    val pageCount: Int,
    val hasText: Boolean,
    val addedAt: Long,
    val lastOpenedAt: Long,
    val resumePageIndex: Int,
    val resumeCharOffset: Int,
    val language: String?,
    val finished: Boolean,
    val totalChars: Int,
    val author: String?,
    val hasCover: Boolean,
)
