package com.kurtulusocl.bookreader.backup

import com.kurtulusocl.bookreader.data.BookIdentity
import com.kurtulusocl.bookreader.settings.PronunciationRule
import com.kurtulusocl.bookreader.settings.ThemeMode

/** Where the user stopped in a book; [updatedAt] tells which of two positions of the same book is the newer. */
data class BackupPosition(val pageIndex: Int, val charOffset: Int, val updatedAt: Long)

/** A place in a book the user marked. */
data class BackupBookmark(val pageIndex: Int, val charOffset: Int, val snippet: String, val createdAt: Long)

/**
 * What a backup keeps about one book. The book file itself is not kept (it would make the backup huge): the user adds
 * the file again and the book is found by its [identity].
 */
data class BackupBook(
    val identity: BookIdentity,
    val language: String?,
    val finished: Boolean,
    val position: BackupPosition?,
    val bookmarks: List<BackupBookmark>,
)

/**
 * The settings a backup keeps. A value that is null is not in the backup (an older or a newer app did not write it),
 * and restoring leaves that setting as it is.
 */
data class BackupSettings(
    val themeMode: ThemeMode?,
    val headsetButtonsEnabled: Boolean?,
    val headsetPressWindowMs: Int?,
    val skipUrls: Boolean?,
    val skipHeadersFooters: Boolean?,
    val skipFootnotes: Boolean?,
    val speechRate: Float?,
    val pronunciation: List<PronunciationRule>?,
)

/** The whole content of a backup file. [settings] is null when the file holds no settings. */
data class BackupContent(
    val createdAt: Long,
    val books: List<BackupBook>,
    val settings: BackupSettings?,
)

/** What was written into a backup file. */
data class BackupSummary(val books: Int, val bookmarks: Int)

/** What a restore did: [matched] books were found in the library, [waiting] are kept for books that are added later. */
data class RestoreSummary(val matched: Int, val waiting: Int)
