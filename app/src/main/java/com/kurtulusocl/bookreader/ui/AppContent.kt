package com.kurtulusocl.bookreader.ui

import com.kurtulusocl.bookreader.Incoming
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.kurtulusocl.bookreader.backup.BackupManager
import com.kurtulusocl.bookreader.data.BookRepository
import com.kurtulusocl.bookreader.settings.AppSettings
import com.kurtulusocl.bookreader.settings.PronunciationList
import com.kurtulusocl.bookreader.speech.PlaybackController
import com.kurtulusocl.bookreader.speech.ReadingTimeEstimator
import com.kurtulusocl.bookreader.ui.library.LibraryScreen
import com.kurtulusocl.bookreader.ui.reader.ReaderScreen
import com.kurtulusocl.bookreader.ui.settings.SettingsScreen

/**
 * Chooses between the library, the settings and the book being read. When the app is opened (for example from
 * the notification) while a book is being listened to, it opens straight on that book. Leaving the reader
 * does not stop listening. A book that another app sent ([incomingBook]) is added in the library, whatever
 * screen was open. Every time [showLibraryRequest] grows (the "open library" button of the home screen widget) the
 * library is shown, whatever screen was open.
 */
@Composable
fun AppContent(
    repository: BookRepository,
    playback: PlaybackController,
    settings: AppSettings,
    readingTime: ReadingTimeEstimator,
    pronunciation: PronunciationList,
    backup: BackupManager,
    showLibraryRequest: Int = 0,
    incomingBook: Incoming? = null,
    onIncomingBookHandled: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var openBookId by rememberSaveable {
        mutableStateOf(playback.state.value.takeIf { it.sessionActive }?.bookId)
    }
    var settingsVisible by rememberSaveable { mutableStateOf(false) }
    // A book that another app sent is added through the library, so the library must be what is on the screen.
    LaunchedEffect(incomingBook) {
        if (incomingBook != null) {
            openBookId = null
            settingsVisible = false
        }
    }
    LaunchedEffect(showLibraryRequest) {
        if (showLibraryRequest > 0) {
            openBookId = null
            settingsVisible = false
        }
    }
    val bookId = openBookId
    when {
        bookId != null -> ReaderScreen(
            repository = repository,
            playback = playback,
            settings = settings,
            readingTime = readingTime,
            bookId = bookId,
            onClose = { openBookId = null },
            modifier = modifier,
        )
        settingsVisible -> SettingsScreen(
            settings = settings,
            pronunciation = pronunciation,
            backup = backup,
            onBack = { settingsVisible = false },
            modifier = modifier,
        )
        else -> LibraryScreen(
            repository = repository,
            playback = playback,
            settings = settings,
            readingTime = readingTime,
            onOpenBook = { openBookId = it },
            onOpenSettings = { settingsVisible = true },
            incomingBook = incomingBook,
            onIncomingBookHandled = onIncomingBookHandled,
            modifier = modifier,
        )
    }
}
