package com.kurtulusocl.bookreader.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {

    /** The bookmarks of a book in reading order. Emits again after every change. */
    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY pageIndex, charOffset")
    fun observe(bookId: String): Flow<List<BookmarkEntity>>

    /** The bookmarks of every book. */
    @Query("SELECT * FROM bookmarks ORDER BY bookId, pageIndex, charOffset")
    suspend fun all(): List<BookmarkEntity>

    @Insert
    suspend fun insert(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun delete(id: Long)

    /** Whether the same sentence of the same page is already marked. */
    @Query("SELECT COUNT(*) FROM bookmarks WHERE bookId = :bookId AND pageIndex = :pageIndex AND charOffset = :charOffset")
    suspend fun count(bookId: String, pageIndex: Int, charOffset: Int): Int
}
