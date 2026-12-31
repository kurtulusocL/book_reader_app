package com.kurtulusocl.bookreader.backup

import com.kurtulusocl.bookreader.data.BookFormat
import com.kurtulusocl.bookreader.data.BookIdentity
import com.kurtulusocl.bookreader.data.db.BookDao
import com.kurtulusocl.bookreader.data.db.BookEntity
import com.kurtulusocl.bookreader.data.db.BookmarkDao
import com.kurtulusocl.bookreader.data.db.BookmarkEntity
import com.kurtulusocl.bookreader.data.db.ReadingPositionEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** [LibraryBackup] and [PendingRestore] over the Room database; the entries that wait are kept in [pending]. */
class RoomLibraryBackup(
    private val bookDao: BookDao,
    private val bookmarkDao: BookmarkDao,
    private val pending: PendingRestoreStore,
    private val matcher: BackupMatcher,
) : LibraryBackup, PendingRestore {

    /** A restore and the adding of a book must not change the waiting entries at the same time. */
    private val lock = Mutex()

    override suspend fun snapshot(): List<BackupBook> = lock.withLock {
        val positions = bookDao.allPositions().associateBy { it.bookId }
        val bookmarks = bookmarkDao.all().groupBy { it.bookId }
        val inLibrary = bookDao.allBooks().map { book ->
            BackupBook(
                identity = identityOf(book),
                language = book.language,
                finished = book.finished,
                position = positions[book.id]?.let { BackupPosition(it.pageIndex, it.charOffset, it.updatedAt) },
                bookmarks = bookmarks[book.id].orEmpty()
                    .map { BackupBookmark(it.pageIndex, it.charOffset, it.snippet, it.createdAt) },
            )
        }
        // What is still waiting for its book belongs to the user's data too; a new backup must not lose it.
        inLibrary + pending.read()
    }

    override suspend fun restore(books: List<BackupBook>): LibraryRestoreResult = lock.withLock {
        val targets = bookDao.allBooks().map { BookTarget(it.id, identityOf(it)) }
        val matching = matcher.match(targets, books)
        for ((bookId, entry) in matching.matches) apply(bookId, entry)
        pending.write(matching.unmatched)
        LibraryRestoreResult(matched = matching.matches.size, waiting = matching.unmatched.size)
    }

    override suspend fun applyTo(bookId: String, identity: BookIdentity): Boolean = lock.withLock {
        val waiting = pending.read()
        if (waiting.isEmpty()) return@withLock false
        val matching = matcher.match(listOf(BookTarget(bookId, identity)), waiting)
        val match = matching.matches.firstOrNull() ?: return@withLock false
        apply(match.first, match.second)
        pending.write(matching.unmatched)
        true
    }

    private fun identityOf(book: BookEntity) = BookIdentity(book.displayName, BookFormat.fromStored(book.format))

    private suspend fun apply(bookId: String, entry: BackupBook) {
        val book = bookDao.findBook(bookId) ?: return
        entry.language?.let { bookDao.setLanguage(bookId, it) }
        // A book that was finished stays finished; the mark is only taken off by hand.
        if (entry.finished) bookDao.setFinished(bookId, true)
        entry.position?.let { saved ->
            val current = bookDao.findPosition(bookId)
            if (current == null || saved.updatedAt > current.updatedAt) {
                val lastPage = (book.pageCount - 1).coerceAtLeast(0)
                bookDao.savePosition(
                    ReadingPositionEntity(
                        bookId = bookId,
                        pageIndex = saved.pageIndex.coerceIn(0, lastPage),
                        updatedAt = saved.updatedAt,
                        charOffset = saved.charOffset.coerceAtLeast(0),
                    ),
                )
            }
        }
        for (mark in entry.bookmarks) {
            if (bookmarkDao.count(bookId, mark.pageIndex, mark.charOffset) == 0) {
                bookmarkDao.insert(
                    BookmarkEntity(0, bookId, mark.pageIndex, mark.charOffset, mark.snippet, mark.createdAt),
                )
            }
        }
    }
}
