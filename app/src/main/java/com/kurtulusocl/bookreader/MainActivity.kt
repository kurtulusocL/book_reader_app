package com.kurtulusocl.bookreader

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.kurtulusocl.bookreader.settings.ThemeMode
import com.kurtulusocl.bookreader.ui.AppContent
import com.kurtulusocl.bookreader.ui.theme.BookReaderTheme

class MainActivity : ComponentActivity() {

    /** A book file or a text that another app sent ("Open with" or "Share") and the library has not taken yet. */
    private var incomingBook by mutableStateOf<Incoming?>(null)

    /** Grows every time the library is asked for (the "open library" button of the widget). */
    private var showLibraryRequest by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // After a rotation or a restore Android hands over the original intent again; its book was handled the first time.
        if (savedInstanceState == null) {
            incomingBook = IncomingBook.of(intent)
            if (intent.action == ACTION_SHOW_LIBRARY) showLibraryRequest++
        }
        val container = (application as BookReaderApplication).container
        setContent {
            val themeMode by container.appSettings.themeMode.collectAsState()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // The icons of the status and navigation bars must fit the theme the user chose, not the system's.
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                )
                onDispose { }
            }
            BookReaderTheme(darkTheme = darkTheme) {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    AppContent(
                        repository = container.bookRepository,
                        playback = container.playback,
                        settings = container.appSettings,
                        readingTime = container.readingTime,
                        pronunciation = container.pronunciation,
                        backup = container.backupManager,
                        showLibraryRequest = showLibraryRequest,
                        incomingBook = incomingBook,
                        onIncomingBookHandled = { incomingBook = null },
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            }
        }
    }

    /** The app is already open and another app sends it a book. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ACTION_SHOW_LIBRARY) showLibraryRequest++
        IncomingBook.of(intent)?.let { incomingBook = it }
    }

    companion object {
        /** Opens the app on the library, even while a book is open (sent by the home screen widget). */
        const val ACTION_SHOW_LIBRARY = "com.kurtulusocl.bookreader.action.SHOW_LIBRARY"
    }
}
