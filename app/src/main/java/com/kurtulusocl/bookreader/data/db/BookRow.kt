package com.kurtulusocl.bookreader.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded

/** A book together with where the user stopped (both are null if there is no saved position yet). */
data class BookRow(
    @Embedded val book: BookEntity,
    @ColumnInfo(name = "resumePageIndex") val resumePageIndex: Int?,
    @ColumnInfo(name = "resumeCharOffset") val resumeCharOffset: Int?,
)
