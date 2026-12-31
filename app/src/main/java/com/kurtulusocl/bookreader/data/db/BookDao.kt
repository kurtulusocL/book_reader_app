package com.kurtulusocl.bookreader.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class BookDao {

    /** All books, the most recently listened to first. Emits again whenever a book or a position changes. */
    @Query(
        "SELECT b.*, p.pageIndex AS resumePageIndex, p.charOffset AS resumeCharOffset FROM books AS b " +
            "LEFT JOIN reading_positions AS p ON p.bookId = b.id " +
            "ORDER BY b.lastOpenedAt DESC",
    )
    abstract fun observeRows(): Flow<List<BookRow>>

    @Query(
        "SELECT b.*, p.pageIndex AS resumePageIndex, p.charOffset AS resumeCharOffset FROM books AS b " +
            "LEFT JOIN reading_positions AS p ON p.bookId = b.id " +
            "WHERE b.id = :id",
    )
    abstract suspend fun findRow(id: String): BookRow?

    @Insert
    abstract suspend fun insert(book: BookEntity)

    /** The id and the name of every book of this kind. */
    @Query("SELECT id, displayName FROM books WHERE format = :format")
    abstract suspend fun namesOfFormat(format: String): List<BookNameRow>

    /** Every book, the one added first coming first. */
    @Query("SELECT * FROM books ORDER BY addedAt, id")
    abstract suspend fun allBooks(): List<BookEntity>

    @Query("SELECT * FROM books WHERE id = :id")
    abstract suspend fun findBook(id: String): BookEntity?

    @Query("SELECT * FROM reading_positions")
    abstract suspend fun allPositions(): List<ReadingPositionEntity>

    @Query("SELECT * FROM reading_positions WHERE bookId = :bookId")
    abstract suspend fun findPosition(bookId: String): ReadingPositionEntity?

    /** Also removes the book's reading position and cached text (foreign key cascade). */
    @Query("DELETE FROM books WHERE id = :id")
    abstract suspend fun delete(id: String)

    @Query("UPDATE books SET lastOpenedAt = :time WHERE id = :id")
    abstract suspend fun touch(id: String, time: Long)

    @Query("UPDATE books SET language = :language WHERE id = :id")
    abstract suspend fun setLanguage(id: String, language: String)

    @Query("UPDATE books SET finished = :finished WHERE id = :id")
    abstract suspend fun setFinished(id: String, finished: Boolean)

    /** Stores what was read from the book file after it was added, and remembers that it was read. */
    @Query(
        "UPDATE books SET author = :author, hasCover = :hasCover, totalChars = :totalChars, detailsRead = 1 " +
            "WHERE id = :id",
    )
    abstract suspend fun setDetails(id: String, author: String?, hasCover: Boolean, totalChars: Int)

    /** Makes every book count as not read yet, so that its details are read again. */
    @Query("UPDATE books SET detailsRead = 0")
    abstract suspend fun markAllDetailsStale()

    /** Books whose author, cover and length were not read yet, such as books added before these existed. */
    @Query("SELECT id FROM books WHERE detailsRead = 0")
    abstract suspend fun idsWithoutDetails(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertPosition(position: ReadingPositionEntity)

    /** Saves the position and marks the book as listened to just now, in one transaction. */
    @Transaction
    open suspend fun savePosition(position: ReadingPositionEntity) {
        upsertPosition(position)
        touch(position.bookId, position.updatedAt)
    }
}
