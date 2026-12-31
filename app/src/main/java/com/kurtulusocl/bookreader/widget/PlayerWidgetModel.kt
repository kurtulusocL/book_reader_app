package com.kurtulusocl.bookreader.widget

/**
 * What the home screen widget shows.
 *
 * @property bookId the book on show; null when the library has no books.
 * @property pageIndex zero-based page where the book is.
 * @property playing true while the book is being read aloud.
 */
data class PlayerWidgetModel(
    val bookId: String?,
    val title: String,
    val pageIndex: Int,
    val pageCount: Int,
    val hasCover: Boolean,
    val playing: Boolean,
) {
    companion object {
        /** The widget of a library without books. */
        val EMPTY = PlayerWidgetModel(bookId = null, title = "", pageIndex = 0, pageCount = 0, hasCover = false, playing = false)
    }
}
