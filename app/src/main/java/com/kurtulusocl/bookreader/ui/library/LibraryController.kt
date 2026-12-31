package com.kurtulusocl.bookreader.ui.library

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kurtulusocl.bookreader.Incoming
import com.kurtulusocl.bookreader.R
import com.kurtulusocl.bookreader.data.BookImportException
import com.kurtulusocl.bookreader.data.BookRepository
import com.kurtulusocl.bookreader.speech.PlaybackController
import com.kurtulusocl.bookreader.text.BookOpenException
import com.kurtulusocl.bookreader.text.UrlRemover
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Adds and deletes books for the library screen.
 *
 * @param linkMaxExtraChars shared text that holds a web address and no more than this many other characters (a page
 * title and its link, for example) is a shared link, not a text to read.
 */
class LibraryController(
    private val repository: BookRepository,
    private val playback: PlaybackController,
    private val scope: CoroutineScope,
    private val linkMaxExtraChars: Int,
) {

    private val urlRemover = UrlRemover()

    var importState: ImportState by mutableStateOf(ImportState.Idle)
        private set

    /** Adds the book the user picked inside the app. */
    fun addBook(uri: Uri?) {
        if (uri != null) startImport { repository.addBook(uri) }
    }

    /** Takes in what another app sent: a book file ("Open with" or "Share") or a shared text. */
    fun receive(incoming: Incoming) {
        when (incoming) {
            is Incoming.BookFile -> addSharedBook(incoming.uri)
            is Incoming.SharedText -> addSharedText(incoming.text, incoming.title)
        }
    }

    /**
     * Adds a book that another app sent. Nothing is added when the library already holds a book with the same name,
     * because such files tend to be opened again and again.
     */
    private fun addSharedBook(uri: Uri) {
        startImport {
            if (repository.containsBookLike(uri)) {
                throw AlreadyAdded()
            }
            repository.addBook(uri)
        }
    }

    /** Adds a shared text as a book. A shared link cannot be read, because the app does not open web pages. */
    private fun addSharedText(text: String, title: String?) {
        if (isLinkOnly(text)) {
            importState = ImportState.Failed(R.string.error_shared_link_only)
            return
        }
        startImport { repository.addText(text, title) }
    }

    private fun isLinkOnly(text: String): Boolean {
        val trimmed = text.trim()
        val rest = urlRemover.remove(trimmed).trim()
        return rest.length < trimmed.length && rest.length <= linkMaxExtraChars
    }

    private fun startImport(add: suspend () -> Unit) {
        if (importState is ImportState.Importing) return
        importState = ImportState.Importing
        scope.launch {
            importState = try {
                add()
                ImportState.Idle
            } catch (error: AlreadyAdded) {
                ImportState.Failed(R.string.error_book_already_added)
            } catch (error: BookImportException) {
                ImportState.Failed(messageFor(error.reason))
            } catch (error: BookOpenException) {
                ImportState.Failed(R.string.error_open_failed)
            } catch (error: SecurityException) {
                // The sending app did not allow this app to read the file.
                ImportState.Failed(R.string.error_import_failed)
            }
        }
    }

    /** The library already holds a book with the name and kind of the file that was sent. */
    private class AlreadyAdded : Exception()

    /** The user's own "finished" or "not finished" mark. */
    fun setFinished(id: String, finished: Boolean) {
        scope.launch { repository.setFinished(id, finished) }
    }

    /** A book that is being listened to stops first, then it is deleted. */
    fun deleteBook(id: String) {
        playback.closeBook(id)
        scope.launch { repository.deleteBook(id) }
    }

    @StringRes
    private fun messageFor(reason: BookImportException.Reason): Int = when (reason) {
        BookImportException.Reason.UNSUPPORTED_FILE -> R.string.error_unsupported_file
        BookImportException.Reason.COPY_FAILED -> R.string.error_import_failed
    }
}
