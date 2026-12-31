package com.kurtulusocl.bookreader.data

import android.net.Uri
import java.io.File
import kotlinx.coroutines.flow.Flow

/** The library: books, where the user stopped in each of them, their language, bookmarks and the cache of their text. */
interface BookRepository {

    /** All books, the most recently listened to first. Emits again after every change. */
    fun observeBooks(): Flow<List<Book>>

    /**
     * Copies the PDF, EPUB, Word or text file behind [uri] into the library.
     *
     * @throws BookImportException when the file cannot be copied or is not a supported book.
     * @throws com.kurtulusocl.bookreader.text.BookOpenException when the book cannot be read or has no pages.
     */
    suspend fun addBook(uri: Uri): Book

    /**
     * Adds a text that another app shared as a book of its own.
     *
     * @param title the name of the book; the beginning of the text when null or blank.
     * @throws BookImportException when the text cannot be saved.
     * @throws com.kurtulusocl.bookreader.text.BookOpenException when the text cannot be read as a book.
     */
    suspend fun addText(text: String, title: String?): Book

    /**
     * Whether the library already holds the file behind [uri]: a book of the same kind with the same name (letter
     * case ignored, and the date that was added to a repeated name does not count) whose file is as big, when the
     * size can be told. A file with the same name but another size is another book. False when the name cannot be
     * told. Used for files that other apps send.
     */
    suspend fun containsBookLike(uri: Uri): Boolean

    /** Deletes the book, its file, its reading position, its bookmarks and its cached text. */
    suspend fun deleteBook(id: String)

    /**
     * Opens a book for reading and marks it as listened to now. The language of a book added before
     * language detection existed is detected here, once.
     *
     * @throws com.kurtulusocl.bookreader.text.BookOpenException when the book or its file does not exist or cannot be read.
     */
    suspend fun openBook(id: String): OpenedBook

    /**
     * Remembers that the user is at [charOffset] of page [pageIndex] and marks the book as listened to now.
     */
    suspend fun savePosition(bookId: String, pageIndex: Int, charOffset: Int)

    /** Stores the language the user chose for the book. */
    suspend fun setLanguage(bookId: String, languageTag: String)

    /** Marks the book as finished, or as not finished. */
    suspend fun setFinished(bookId: String, finished: Boolean)

    /**
     * Reads the author, the cover and the length of books that were added before these existed. Done once per book;
     * a book that cannot be read now is tried again at the next start.
     */
    suspend fun backfillBookDetails()

    /** Makes [backfillBookDetails] read every book again, for example after the app learned to read more from books. */
    suspend fun markDetailsStale()

    /** The file that holds the cover picture of the book; it exists only when [Book.hasCover] is true. */
    fun coverFile(bookId: String): File

    /** The bookmarks of a book in reading order. Emits again after every change. */
    fun observeBookmarks(bookId: String): Flow<List<Bookmark>>

    /** Marks a place; marking a place that is already marked does nothing. Returns false in that case. */
    suspend fun addBookmark(bookId: String, pageIndex: Int, charOffset: Int, snippet: String): Boolean

    suspend fun deleteBookmark(id: Long)

    /** Deletes the cached text of books that were not listened to for a while, and cache from older versions. */
    suspend fun evictStaleCache()
}
