package com.kurtulusocl.bookreader.backup

import com.kurtulusocl.bookreader.data.BookIdentity

/** What a restore did to the library. */
data class LibraryRestoreResult(val matched: Int, val waiting: Int)

/** The part of a backup that belongs to the books of the library. */
interface LibraryBackup {

    /** What the backup keeps about every book, including the books a restore is still waiting for. */
    suspend fun snapshot(): List<BackupBook>

    /**
     * Puts the saved state into the books of the library that [books] belong to. The reading position of a book is
     * replaced only when the saved one is newer, bookmarks are added to the ones the book has, and a book that was
     * finished stays finished. Entries without a book in the library are kept for books that are added later.
     */
    suspend fun restore(books: List<BackupBook>): LibraryRestoreResult
}

/** The state that a restore kept for books that were not in the library yet. */
interface PendingRestore {

    /** Puts the kept state into the book that was just added, if some was kept for it. True if some was. */
    suspend fun applyTo(bookId: String, identity: BookIdentity): Boolean
}
