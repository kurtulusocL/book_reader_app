package com.kurtulusocl.bookreader

import android.app.Application
import android.database.sqlite.SQLiteException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.kurtulusocl.bookreader.widget.PlayerWidgetProvider

class BookReaderApplication : Application() {

    val container by lazy { AppContainer(this) }

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // Android runs no code while the app is closed, so expired cached text is removed whenever the app starts.
        applicationScope.launch {
            // The widgets on the home screen are redrawn while the app lives; the process may have been started by a tap on one.
            if (PlayerWidgetProvider.isInUse(this@BookReaderApplication)) container.widgetUpdater.start()
            try {
                container.bookRepository.evictStaleCache()
                val detailsVersion = resources.getInteger(R.integer.book_details_version)
                if (container.appSettings.bookDetailsVersion < detailsVersion) {
                    container.bookRepository.markDetailsStale()
                    container.appSettings.bookDetailsVersion = detailsVersion
                }
                container.bookRepository.backfillBookDetails()
            } catch (error: SQLiteException) {
                // Cleaning the cache is best effort; it is tried again at the next start.
            }
        }
    }
}
