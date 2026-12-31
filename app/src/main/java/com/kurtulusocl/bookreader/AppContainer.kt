package com.kurtulusocl.bookreader

import android.content.Context
import com.kurtulusocl.bookreader.backup.AppSettingsBackup
import com.kurtulusocl.bookreader.backup.BackupCodec
import com.kurtulusocl.bookreader.backup.BackupManager
import com.kurtulusocl.bookreader.backup.BackupMatcher
import com.kurtulusocl.bookreader.backup.PendingRestoreStore
import com.kurtulusocl.bookreader.backup.RoomLibraryBackup
import com.kurtulusocl.bookreader.data.BookFormat
import com.kurtulusocl.bookreader.data.BookImporter
import com.kurtulusocl.bookreader.data.BookRepository
import com.kurtulusocl.bookreader.data.BookStorage
import com.kurtulusocl.bookreader.data.DuplicateNames
import com.kurtulusocl.bookreader.data.RoomBookRepository
import com.kurtulusocl.bookreader.data.db.AppDatabase
import com.kurtulusocl.bookreader.language.BookLanguageResolver
import com.kurtulusocl.bookreader.language.LanguageProfiles
import com.kurtulusocl.bookreader.language.StopWordLanguageDetector
import com.kurtulusocl.bookreader.docx.DocxTextSource
import com.kurtulusocl.bookreader.epub.EpubTextSource
import com.kurtulusocl.bookreader.pdf.PdfiumTextSource
import com.kurtulusocl.bookreader.plaintext.PlainTextSource
import com.kurtulusocl.bookreader.search.BookSearcher
import com.kurtulusocl.bookreader.search.LetterFolding
import com.kurtulusocl.bookreader.settings.AppSettings
import com.kurtulusocl.bookreader.settings.PronunciationList
import com.kurtulusocl.bookreader.text.TextPaginator
import com.kurtulusocl.bookreader.widget.PlayerWidgetCommands
import com.kurtulusocl.bookreader.widget.PlayerWidgetUpdater
import com.kurtulusocl.bookreader.widget.PlayerWidgetViews
import com.kurtulusocl.bookreader.speech.BookReaderEngine
import com.kurtulusocl.bookreader.speech.PlaybackController
import com.kurtulusocl.bookreader.speech.ReadingTimeEstimator
import com.kurtulusocl.bookreader.speech.SentenceSplitter
import com.kurtulusocl.bookreader.speech.SharedPreferencesPlaybackSettings
import com.kurtulusocl.bookreader.speech.TextToSpeechSpeaker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.util.concurrent.TimeUnit

private const val PERCENT = 100f

/** Creates the app-wide objects once and shares them (manual dependency injection). */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext
    private val resources = appContext.resources
    private val database by lazy { AppDatabase.create(appContext) }
    private val storage by lazy { BookStorage(appContext) }

    private val languageResolver by lazy {
        BookLanguageResolver(
            detector = StopWordLanguageDetector(
                profiles = LanguageProfiles.load(resources),
                minWords = resources.getInteger(R.integer.language_min_words),
                minStopWordPercent = resources.getInteger(R.integer.language_min_stop_word_percent),
            ),
            samplePages = resources.getInteger(R.integer.language_sample_pages),
            minPageChars = resources.getInteger(R.integer.language_min_page_chars),
            maxPageScan = resources.getInteger(R.integer.language_max_page_scan),
            maxCharsPerPage = resources.getInteger(R.integer.language_sample_chars_per_page),
        )
    }

    /** The user's choices for the look of the app. */
    val appSettings: AppSettings by lazy { AppSettings(appContext) }

    private val textPaginator by lazy { TextPaginator(resources.getInteger(R.integer.text_page_chars)) }

    val bookRepository: BookRepository by lazy {
        RoomBookRepository(
            bookDao = database.bookDao(),
            pageTextDao = database.pageTextDao(),
            bookmarkDao = database.bookmarkDao(),
            importer = BookImporter(appContext, storage),
            storage = storage,
            textSources = mapOf(
                BookFormat.PDF to PdfiumTextSource(appContext),
                BookFormat.EPUB to EpubTextSource(textPaginator, resources.getInteger(R.integer.epub_max_cover_bytes)),
                BookFormat.DOCX to DocxTextSource(textPaginator),
                BookFormat.TXT to PlainTextSource(
                    paginator = textPaginator,
                    fallbackCharset = resources.getString(R.string.txt_fallback_charset),
                    maxBytes = resources.getInteger(R.integer.txt_max_bytes).toLong(),
                    wrappedBlankLinePercent = resources.getInteger(R.integer.txt_wrapped_blank_line_percent),
                ),
            ),
            languageResolver = languageResolver,
            duplicateNames = duplicateNames,
            pendingRestore = libraryBackup,
            cacheVersion = resources.getInteger(R.integer.text_cache_version),
            textOptions = { appSettings.textSkipOptions.value },
            cacheTtlMillis = TimeUnit.DAYS.toMillis(resources.getInteger(R.integer.book_cache_ttl_days).toLong()),
        )
    }

    private val duplicateNames by lazy {
        DuplicateNames(
            separator = resources.getString(R.string.duplicate_name_separator),
            datePattern = resources.getString(R.string.date_stamp_pattern),
            clock = System::currentTimeMillis,
        )
    }

    private val backupCodec by lazy { BackupCodec() }

    private val libraryBackup by lazy {
        RoomLibraryBackup(
            bookDao = database.bookDao(),
            bookmarkDao = database.bookmarkDao(),
            pending = PendingRestoreStore(
                file = File(appContext.filesDir, resources.getString(R.string.pending_restore_file_name)),
                codec = backupCodec,
            ),
            matcher = BackupMatcher(duplicateNames),
        )
    }

    /** Saves the reading positions, bookmarks and settings into a file and puts them back from it. */
    val backupManager: BackupManager by lazy {
        val pressWindows = resources.getIntArray(R.array.headset_press_window_options_ms)
        BackupManager(
            context = appContext,
            library = libraryBackup,
            settings = AppSettingsBackup(
                appSettings = appSettings,
                pronunciation = pronunciation,
                playback = playback,
                speechRateRange = resources.getInteger(R.integer.speech_rate_min_percent) / PERCENT..
                    resources.getInteger(R.integer.speech_rate_max_percent) / PERCENT,
                pressWindowRange = pressWindows.min()..pressWindows.max(),
            ),
            codec = backupCodec,
            maxBytes = resources.getInteger(R.integer.backup_max_bytes),
            fileNameFormat = resources.getString(R.string.backup_file_name_format),
            dateStamp = duplicateNames::today,
        )
    }

    /** Keeps the widgets of the home screen up to date. */
    val widgetUpdater: PlayerWidgetUpdater by lazy {
        PlayerWidgetUpdater(
            context = appContext,
            playback = playback,
            repository = bookRepository,
            views = PlayerWidgetViews(appContext),
            coverMaxEdgePx = resources.getInteger(R.integer.widget_cover_max_edge_px),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
    }

    /** Carries out the buttons of the widget. */
    val widgetCommands: PlayerWidgetCommands by lazy {
        PlayerWidgetCommands(
            context = appContext,
            playback = playback,
            repository = bookRepository,
            loadTimeoutMs = resources.getInteger(R.integer.widget_resume_timeout_ms).toLong(),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        )
    }

    /** The user's pronunciation rules. */
    val pronunciation: PronunciationList by lazy { PronunciationList(appContext) }

    private val playbackSettings by lazy { SharedPreferencesPlaybackSettings(appContext) }

    /** Estimates the time left in a book from the speed the voice was measured to read at. */
    val readingTime: ReadingTimeEstimator by lazy {
        ReadingTimeEstimator(
            settings = playbackSettings,
            defaultCharsPerSecond = resources.getInteger(R.integer.reading_default_chars_per_second).toFloat(),
            minSampleChars = resources.getInteger(R.integer.reading_speed_min_sample_chars),
            minSampleMs = resources.getInteger(R.integer.reading_speed_min_sample_ms).toLong(),
            smoothingPercent = resources.getInteger(R.integer.reading_speed_smoothing_percent),
            minCharsPerSecond = resources.getInteger(R.integer.reading_speed_min_chars_per_second).toFloat(),
            maxCharsPerSecond = resources.getInteger(R.integer.reading_speed_max_chars_per_second).toFloat(),
        )
    }

    /** Reads books aloud. It lives as long as the app, so listening goes on when the screen is left. */
    val playback: PlaybackController by lazy {
        BookReaderEngine(
            context = appContext,
            repository = bookRepository,
            speaker = TextToSpeechSpeaker(appContext),
            splitter = SentenceSplitter(resources.getInteger(R.integer.speech_max_chunk_chars)),
            settings = playbackSettings,
            paragraphPauseMs = resources.getInteger(R.integer.speech_paragraph_pause_ms).toLong(),
            startSilenceMs = resources.getInteger(R.integer.speech_start_silence_ms).toLong(),
            sleepTimerCheckMs = resources.getInteger(R.integer.sleep_timer_check_ms).toLong(),
            searcher = BookSearcher(
                maxResults = resources.getInteger(R.integer.search_max_results),
                snippetRadius = resources.getInteger(R.integer.search_snippet_chars),
                folding = LetterFolding.load(resources),
            ),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            textOptions = { appSettings.textSkipOptions.value },
            readingTime = readingTime,
            speechText = pronunciation::apply,
            emptySentencePauseMs = resources.getInteger(R.integer.pronunciation_empty_sentence_pause_ms).toLong(),
        )
    }
}
