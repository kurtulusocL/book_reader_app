package com.kurtulusocl.bookreader.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface PageTextDao {

    /** The cached text of a page, or null if it is not cached (an empty string is a valid cached page). */
    @Query("SELECT text FROM page_texts WHERE bookId = :bookId AND pageIndex = :pageIndex AND version = :version")
    suspend fun find(bookId: String, pageIndex: Int, version: Int): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PageTextEntity)

    /** Deletes the cached text of every book that was last listened to before [threshold]. */
    @Query("DELETE FROM page_texts WHERE bookId IN (SELECT id FROM books WHERE lastOpenedAt < :threshold)")
    suspend fun deleteForBooksNotOpenedSince(threshold: Long)

    /** Deletes cached text created by another version of the text extraction. */
    @Query("DELETE FROM page_texts WHERE version != :version")
    suspend fun deleteOtherVersions(version: Int)
}
