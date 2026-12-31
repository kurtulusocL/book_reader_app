package com.kurtulusocl.bookreader.data

import android.database.sqlite.SQLiteException
import android.net.Uri
import android.util.Log
import java.io.File
import com.kurtulusocl.bookreader.backup.PendingRestore
import com.kurtulusocl.bookreader.data.db.BookDao
import com.kurtulusocl.bookreader.data.db.BookEntity
import com.kurtulusocl.bookreader.data.db.BookRow
import com.kurtulusocl.bookreader.data.db.BookmarkDao
import com.kurtulusocl.bookreader.data.db.BookmarkEntity
import com.kurtulusocl.bookreader.data.db.PageTextDao
import com.kurtulusocl.bookreader.data.db.ReadingPositionEntity
import com.kurtulusocl.bookreader.language.BookLanguageResolver
import com.kurtulusocl.bookreader.text.BookOpenException
import com.kurtulusocl.bookreader.text.BookSession
import com.kurtulusocl.bookreader.text.BookTextSource
import com.kurtulusocl.bookreader.text.FilteringBookSession
import com.kurtulusocl.bookreader.text.TextSkipOptions
import com.kurtulusocl.bookreader.text.UrlRemover
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * [BookRepository] that keeps the library in a Room database and the book files in the app's private storage.
 *
 * @param textSources opens the files of each kind of book.
 * @param duplicateNames gives a book whose name is taken the date it was added behind its name.
 * @param pendingRestore puts the state saved in a backup (reading position, bookmarks) into a book that is added.
 * @param cacheVersion version stamp of cached text; text with another stamp is never used. It is combined with
 * the text options, because a PDF is extracted differently when headers or footnotes are left out.
 * @param textOptions what to leave out of the text; read each time a book is opened.
 * @param cacheTtlMillis cached text of a book not listened to for this long is deleted by [evictStaleCache].
 */
class RoomBookRepository(
    private val bookDao: BookDao,
    private val pageTextDao: PageTextDao,
    private val bookmarkDao: BookmarkDao,
    private val importer: BookImporter,
    private val storage: BookStorage,
    private val textSources: Map<BookFormat, BookTextSource>,
    private val languageResolver: BookLanguageResolver,
    private val duplicateNames: DuplicateNames,
    private val pendingRestore: PendingRestore,
    private val cacheVersion: Int,
    private val textOptions: () -> TextSkipOptions,
    private val cacheTtlMillis: Long,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
) : BookRepository {

    private val urlRemover = UrlRemover()

    override fun observeBooks(): Flow<List<Book>> =
        bookDao.observeRows().map { rows -> rows.map { it.toBook() } }

    override suspend fun addBook(uri: Uri): Book = store(importer.import(uri))

    override suspend fun addText(text: String, title: String?): Book = store(importer.importText(text, title))

    /** Reads the book that was copied into the app's storage and adds it to the library; its copy is deleted on failure. */
    private suspend fun store(imported: ImportedBook): Book {
        var stored = false
        try {
            val info = inspect(imported)
            val now = clock()
            // Two books never share a name: the later one gets the date, so a backup can tell them apart.
            val name = duplicateNames.unique(
                imported.displayName,
                bookDao.namesOfFormat(imported.format.name).map { it.displayName },
            )
            val entity = BookEntity(
                id = imported.id,
                displayName = name,
                pageCount = info.pageCount,
                hasText = info.hasText,
                addedAt = now,
                lastOpenedAt = now,
                language = info.language,
                format = imported.format.name,
                totalChars = info.totalChars,
                author = info.author,
                hasCover = info.hasCover,
                detailsRead = true,
            )
            withContext(NonCancellable) {
                bookDao.insert(entity)
                stored = true
            }
            val restored = restoreSavedState(entity.id, BookIdentity(name, imported.format))
            val row = if (restored) bookDao.findRow(entity.id) else null
            return row?.toBook() ?: entity.toBook(resumePageIndex = null, resumeCharOffset = null)
        } finally {
            if (!stored) {
                withContext(NonCancellable + ioDispatcher) { storage.delete(imported.id) }
            }
        }
    }

    /** What a backup saved about a book of this name, if the library was restored before the book was added. */
    private suspend fun restoreSavedState(bookId: String, identity: BookIdentity): Boolean =
        try {
            pendingRestore.applyTo(bookId, identity)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // The saved state is a convenience: the book is in the library either way.
            Log.w(TAG, "Could not put the saved state into book $bookId", error)
            false
        }

    override suspend fun containsBookLike(uri: Uri): Boolean {
        val identity = importer.identify(uri) ?: return false
        val size = importer.sizeOf(uri)
        return bookDao.namesOfFormat(identity.format.name).any { row ->
            duplicateNames.sameBase(row.displayName, identity.displayName) &&
                (size == null || hasSize(row.id, identity.format, size))
        }
    }

    private suspend fun hasSize(bookId: String, format: BookFormat, size: Long): Boolean =
        withContext(ioDispatcher) { storage.fileFor(bookId, format).length() == size }

    override suspend fun deleteBook(id: String) {
        withContext(NonCancellable) {
            bookDao.delete(id)
            withContext(ioDispatcher) { storage.delete(id) }
        }
    }

    override suspend fun openBook(id: String): OpenedBook {
        val row = bookDao.findRow(id) ?: throw BookOpenException("Unknown book: $id")
        val format = BookFormat.fromStored(row.book.format)
        val file = storage.fileFor(id, format)
        if (!withContext(ioDispatcher) { file.exists() }) {
            throw BookOpenException("The book file is missing: ${file.name}")
        }
        bookDao.touch(id, clock())
        val textSource = textSourceFor(format)
        val options = textOptions()
        // A PDF is read page by page and its text is cached; the other formats are read as a whole when opened.
        val extracted = if (format == BookFormat.PDF) {
            CachedBookSession(
                bookId = id,
                pageCount = row.book.pageCount,
                containsText = row.book.hasText,
                cacheVersion = options.cacheVersion(cacheVersion),
                cache = pageTextDao,
                openSource = { textSource.open(file, options) },
            )
        } else {
            textSource.open(file, options)
        }
        // Web addresses are removed after the cache, so the setting can change without rebuilding the cache.
        val session = if (options.skipUrls) FilteringBookSession(extracted, urlRemover::remove) else extracted
        var handedOver = false
        try {
            var book = row.toBook()
            if (book.language == null && book.hasText) {
                val detected = detectLanguage(session)
                if (detected != null) {
                    bookDao.setLanguage(id, detected)
                    book = book.copy(language = detected)
                }
            }
            handedOver = true
            return OpenedBook(book = book, session = session)
        } finally {
            if (!handedOver) session.close()
        }
    }

    override suspend fun savePosition(bookId: String, pageIndex: Int, charOffset: Int) {
        withContext(NonCancellable) {
            try {
                bookDao.savePosition(ReadingPositionEntity(bookId, pageIndex, clock(), charOffset))
            } catch (error: SQLiteException) {
                // Remembering the position is best effort: the book may have been deleted in the meantime,
                // and a failed write must never stop the reading.
            }
        }
    }

    override suspend fun setLanguage(bookId: String, languageTag: String) {
        withContext(NonCancellable) { bookDao.setLanguage(bookId, languageTag) }
    }

    override suspend fun setFinished(bookId: String, finished: Boolean) {
        withContext(NonCancellable) { bookDao.setFinished(bookId, finished) }
    }

    override suspend fun markDetailsStale() {
        bookDao.markAllDetailsStale()
    }

    override fun coverFile(bookId: String): File = storage.coverFileFor(bookId)

    override suspend fun backfillBookDetails() {
        for (id in bookDao.idsWithoutDetails()) {
            try {
                val row = bookDao.findRow(id) ?: continue
                val format = BookFormat.fromStored(row.book.format)
                val file = storage.fileFor(id, format)
                if (!withContext(ioDispatcher) { file.exists() }) continue
                textSourceFor(format).open(file, TextSkipOptions.NONE).use { session ->
                    val total = if (row.book.hasText) session.totalChars() else 0L
                    bookDao.setDetails(
                        id = id,
                        author = readAuthor(session),
                        hasCover = saveCover(id, session),
                        totalChars = total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // The details are conveniences: a book that cannot be read now is tried again at the next start.
                Log.w(TAG, "Could not read the details of book $id", error)
            }
        }
    }

    override fun observeBookmarks(bookId: String): Flow<List<Bookmark>> =
        bookmarkDao.observe(bookId).map { rows ->
            rows.map { Bookmark(it.id, it.pageIndex, it.charOffset, it.snippet, it.createdAt) }
        }

    override suspend fun addBookmark(bookId: String, pageIndex: Int, charOffset: Int, snippet: String): Boolean =
        withContext(NonCancellable) {
            try {
                if (bookmarkDao.count(bookId, pageIndex, charOffset) > 0) return@withContext false
                bookmarkDao.insert(BookmarkEntity(0, bookId, pageIndex, charOffset, snippet, clock()))
                true
            } catch (error: SQLiteException) {
                // The book was deleted in the meantime.
                false
            }
        }

    override suspend fun deleteBookmark(id: Long) {
        withContext(NonCancellable) { bookmarkDao.delete(id) }
    }

    override suspend fun evictStaleCache() {
        pageTextDao.deleteForBooksNotOpenedSince(clock() - cacheTtlMillis)
        pageTextDao.deleteOtherVersions(textOptions().cacheVersion(cacheVersion))
    }

    private fun textSourceFor(format: BookFormat): BookTextSource =
        textSources[format] ?: throw BookOpenException("No reader for $format books")

    /** Reads the page count, whether the book has text and its language; the book is closed again right away. */
    private suspend fun inspect(book: ImportedBook): BookInfo {
        try {
            return textSourceFor(book.format).open(book.file, TextSkipOptions.NONE).use { session ->
                if (session.pageCount <= 0) throw BookOpenException("The book has no pages: ${book.displayName}")
                val hasText = session.hasText()
                BookInfo(
                    pageCount = session.pageCount,
                    hasText = hasText,
                    language = if (hasText) detectLanguage(session) else null,
                    totalChars = if (hasText) session.totalChars().coerceAtMost(Int.MAX_VALUE.toLong()).toInt() else 0,
                    author = readAuthor(session),
                    hasCover = saveCover(book.id, session),
                )
            }
        } catch (error: BookOpenException) {
            throw error
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw BookOpenException("Cannot read the book: ${book.displayName}", error)
        }
    }

    /** The language is a convenience: when it cannot be found the book is still usable and the user can choose it. */
    private suspend fun detectLanguage(session: BookSession): String? =
        try {
            languageResolver.resolve(session)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            null
        }

    /** The author and the cover are conveniences: a book whose author or cover cannot be read is still usable. */
    private suspend fun readAuthor(session: BookSession): String? =
        try {
            session.author()?.trim()?.ifEmpty { null }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            null
        }

    /** Saves the cover of the book; true if the book has one. */
    private suspend fun saveCover(bookId: String, session: BookSession): Boolean =
        try {
            val cover = session.cover(storage.coverMaxEdgePx)
            if (cover == null) {
                false
            } else {
                withContext(ioDispatcher) { storage.saveCover(bookId, cover) }.also { cover.recycle() }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            false
        }

    private companion object {
        const val TAG = "RoomBookRepository"
    }

    private class BookInfo(
        val pageCount: Int,
        val hasText: Boolean,
        val language: String?,
        val totalChars: Int,
        val author: String?,
        val hasCover: Boolean,
    )
}

private fun BookRow.toBook(): Book = book.toBook(resumePageIndex, resumeCharOffset)

private fun BookEntity.toBook(resumePageIndex: Int?, resumeCharOffset: Int?): Book = Book(
    id = id,
    displayName = displayName,
    format = BookFormat.fromStored(format),
    pageCount = pageCount,
    hasText = hasText,
    addedAt = addedAt,
    lastOpenedAt = lastOpenedAt,
    resumePageIndex = (resumePageIndex ?: 0).coerceIn(0, pageCount - 1),
    resumeCharOffset = resumeCharOffset ?: 0,
    language = language,
    finished = finished,
    totalChars = totalChars,
    author = author,
    hasCover = hasCover,
)
