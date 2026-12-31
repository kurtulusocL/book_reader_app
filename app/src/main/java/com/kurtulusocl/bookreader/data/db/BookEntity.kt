package com.kurtulusocl.bookreader.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A book in the library.
 *
 * @property id unique identifier, also the name of the stored file.
 * @property format name of the book's [com.kurtulusocl.bookreader.data.BookFormat].
 * @property hasText false when the book has (almost) no text, for example a scanned PDF.
 * @property lastOpenedAt last time the book was opened or its position changed; decides when its cached text expires.
 * @property language language tag of the book's text (for example "tr"); null if it could not be told.
 * @property finished true once the book was read to its end, or after the user marked it as finished.
 * @property author author named by the book itself; null if it names none.
 * @property hasCover true when a cover picture was saved for the book.
 * @property detailsRead true once the author, the cover and the length of the book were read, so it is done only once.
 * @property totalChars number of characters in the whole book, for estimating the time left; 0 when not counted yet.
 */
@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val pageCount: Int,
    val hasText: Boolean,
    val addedAt: Long,
    val lastOpenedAt: Long,
    val language: String? = null,
    @ColumnInfo(defaultValue = "'PDF'") val format: String = "PDF",
    @ColumnInfo(defaultValue = "0") val finished: Boolean = false,
    @ColumnInfo(defaultValue = "0") val totalChars: Int = 0,
    val author: String? = null,
    @ColumnInfo(defaultValue = "0") val hasCover: Boolean = false,
    @ColumnInfo(defaultValue = "0") val detailsRead: Boolean = false,
)
