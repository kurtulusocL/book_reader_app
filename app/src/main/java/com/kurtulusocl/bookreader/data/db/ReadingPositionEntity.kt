package com.kurtulusocl.bookreader.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * Where the user stopped in a book: a page and the character in that page where the last sentence started.
 * There is at most one row per book; it disappears with the book.
 */
@Entity(
    tableName = "reading_positions",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ReadingPositionEntity(
    @PrimaryKey val bookId: String,
    val pageIndex: Int,
    val updatedAt: Long,
    @ColumnInfo(defaultValue = "0") val charOffset: Int = 0,
)
