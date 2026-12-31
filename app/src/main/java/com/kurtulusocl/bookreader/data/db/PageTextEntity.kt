package com.kurtulusocl.bookreader.data.db

import androidx.room.Entity
import androidx.room.ForeignKey

/**
 * Cached text of one page, so the PDF does not have to be read again.
 *
 * @property version the text cache version it was created with; see `text_cache_version` in config.xml.
 */
@Entity(
    tableName = "page_texts",
    primaryKeys = ["bookId", "pageIndex"],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PageTextEntity(
    val bookId: String,
    val pageIndex: Int,
    val version: Int,
    val text: String,
)
