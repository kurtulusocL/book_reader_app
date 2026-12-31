package com.kurtulusocl.bookreader.ui.reader

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import com.kurtulusocl.bookreader.ui.theme.Sizes
import com.kurtulusocl.bookreader.ui.theme.Spacing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.kurtulusocl.bookreader.R
import com.kurtulusocl.bookreader.data.BookRepository
import com.kurtulusocl.bookreader.data.Bookmark
import com.kurtulusocl.bookreader.playback.PlaybackService
import com.kurtulusocl.bookreader.settings.AppSettings
import com.kurtulusocl.bookreader.ui.settings.BatterySettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import com.kurtulusocl.bookreader.speech.LanguageSupport
import com.kurtulusocl.bookreader.speech.PlaybackController
import com.kurtulusocl.bookreader.speech.PlaybackState
import com.kurtulusocl.bookreader.speech.PlaybackStatus
import com.kurtulusocl.bookreader.speech.ReadingTimeEstimator
import com.kurtulusocl.bookreader.ui.remainingChars
import com.kurtulusocl.bookreader.ui.remainingTimeText

/**
 * The player: the text of the page with the sentence being read highlighted, speed, voice and
 * language choices, and the play, pause, page and stop buttons. Leaving this screen does not stop the book.
 */
@Composable
fun ReaderScreen(
    repository: BookRepository,
    playback: PlaybackController,
    settings: AppSettings,
    readingTime: ReadingTimeEstimator,
    bookId: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val playbackState by playback.state.collectAsState()
    // The state may still describe the previously open book for a moment after switching books.
    val state = playbackState.takeIf { it.bookId == bookId }
    val languages = remember { languageOptions(context.resources) }

    LaunchedEffect(bookId) { playback.open(bookId) }
    BackHandler(onBack = onClose)

    var dialog by rememberSaveable { mutableStateOf<ReaderDialog?>(null) }
    var notificationPermissionAsked by rememberSaveable { mutableStateOf(false) }
    var backgroundHintVisible by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val resources = context.resources

    var pendingStartOffset by rememberSaveable { mutableStateOf<Int?>(null) }

    fun startPlayback() {
        val startOffset = pendingStartOffset
        pendingStartOffset = null
        val started = if (startOffset == null) playback.play() else playback.playFrom(state?.pageIndex ?: 0, startOffset)
        if (started) {
            PlaybackService.start(context)
            // Some phones stop apps in the background; tell the user once where to prevent it.
            if (!settings.backgroundHintShown && !BatterySettings.isUnrestricted(context)) {
                settings.backgroundHintShown = true
                backgroundHintVisible = true
            }
        }
    }

    fun addBookmark() {
        val current = state ?: return
        val target = current.bookmarkTarget(resources.getInteger(R.integer.bookmark_snippet_chars))
        scope.launch {
            val added = repository.addBookmark(bookId, current.pageIndex, target.charOffset, target.snippet)
            Toast.makeText(
                context,
                if (added) R.string.bookmark_added else R.string.bookmark_exists,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { startPlayback() },
    )

    /** Android 13 and later need the user's permission to show the notification that controls playback. */
    fun requestStart() {
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !notificationPermissionAsked &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            notificationPermissionAsked = true
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startPlayback()
        }
    }

    fun onPlayPause() {
        if (state?.status == PlaybackStatus.PLAYING) {
            playback.pause()
            return
        }
        requestStart()
    }

    /** Touching a sentence reads on from it; while paused this starts the reading, which may first ask for permission. */
    fun onSentenceTap(charOffset: Int) {
        val current = state ?: return
        if (current.status == PlaybackStatus.PLAYING) {
            playback.playFrom(current.pageIndex, charOffset)
            return
        }
        pendingStartOffset = charOffset
        requestStart()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.Large),
        verticalArrangement = Arrangement.spacedBy(Spacing.Medium),
    ) {
        ReaderTopBar(
            title = state?.bookName.orEmpty(),
            canStop = state?.sessionActive == true,
            bookReady = state?.status == PlaybackStatus.READY || state?.status == PlaybackStatus.PLAYING,
            canChooseVoice = state?.languageTag != null,
            onBack = onClose,
            onStop = playback::stop,
            onAddBookmark = ::addBookmark,
            onMenuItem = { dialog = it },
        )
        ReaderContent(
            state = state,
            readingTime = readingTime,
            onPreviousPage = playback::previousPage,
            onPreviousSentence = playback::previousSentence,
            onPlayPause = ::onPlayPause,
            onNextSentence = playback::nextSentence,
            onNextPage = playback::nextPage,
            onSentenceTap = ::onSentenceTap,
            onRateChange = playback::setSpeechRate,
            onInstallVoice = { SpeechIntents.installVoiceData(context) },
            onSpeechSettings = { SpeechIntents.openSpeechSettings(context) },
            modifier = Modifier.weight(1f),
        )
    }

    ReaderDialogs(
        dialog = dialog,
        state = state,
        languages = languages,
        repository = repository,
        playback = playback,
        bookId = bookId,
        onDismiss = { dialog = null },
        onSpeechSettings = { SpeechIntents.openSpeechSettings(context) },
    )

    if (backgroundHintVisible) {
        AlertDialog(
            onDismissRequest = { backgroundHintVisible = false },
            title = { Text(stringResource(R.string.background_title)) },
            text = { Text(stringResource(R.string.background_hint_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        backgroundHintVisible = false
                        BatterySettings.openBatteryOptimization(context)
                    },
                ) { Text(stringResource(R.string.background_hint_open)) }
            },
            dismissButton = {
                TextButton(onClick = { backgroundHintVisible = false }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
}

/** The things the overflow menu of the reader opens. */
enum class ReaderDialog { GO_TO_PAGE, SEARCH, BOOKMARKS, CHAPTERS, SLEEP_TIMER, VOICE }

/** Shows the dialog the user asked for, if any, and carries out what it chooses. */
@Composable
private fun ReaderDialogs(
    dialog: ReaderDialog?,
    state: PlaybackState?,
    languages: List<LanguageOption>,
    repository: BookRepository,
    playback: PlaybackController,
    bookId: String,
    onDismiss: () -> Unit,
    onSpeechSettings: () -> Unit,
) {
    if (dialog == null || state == null) return
    val resources = LocalContext.current.resources
    val scope = rememberCoroutineScope()
    when (dialog) {
        ReaderDialog.GO_TO_PAGE -> GoToPageDialog(
            pageCount = state.pageCount,
            onGo = { page ->
                playback.goToPage(page)
                onDismiss()
            },
            onDismiss = onDismiss,
        )
        ReaderDialog.SEARCH -> SearchDialog(
            minQueryChars = resources.getInteger(R.integer.search_min_query_chars),
            maxResults = resources.getInteger(R.integer.search_max_results),
            search = playback::search,
            onSelect = { hit ->
                playback.goToPosition(hit.pageIndex, hit.charOffset)
                onDismiss()
            },
            onDismiss = onDismiss,
        )
        ReaderDialog.BOOKMARKS -> {
            val bookmarks by remember(repository, bookId) { repository.observeBookmarks(bookId) }
                .collectAsState(initial = emptyList<Bookmark>())
            BookmarksDialog(
                bookmarks = bookmarks,
                onSelect = { bookmark ->
                    playback.goToPosition(bookmark.pageIndex, bookmark.charOffset)
                    onDismiss()
                },
                onDelete = { bookmark -> scope.launch { repository.deleteBookmark(bookmark.id) } },
                onDismiss = onDismiss,
            )
        }
        ReaderDialog.CHAPTERS -> ChaptersDialog(
            load = playback::chapters,
            onSelect = { chapter ->
                playback.goToPage(chapter.pageIndex)
                onDismiss()
            },
            onDismiss = onDismiss,
        )
        ReaderDialog.SLEEP_TIMER -> SleepTimerDialog(
            presetMinutes = resources.getIntArray(R.array.sleep_timer_presets_minutes).toList(),
            maxMinutes = resources.getInteger(R.integer.sleep_timer_max_minutes),
            timerActive = state.sleepTimerEndsAt != null,
            onSet = { minutes ->
                playback.setSleepTimer(minutes)
                onDismiss()
            },
            onTurnOff = {
                playback.setSleepTimer(null)
                onDismiss()
            },
            onDismiss = onDismiss,
        )
        ReaderDialog.VOICE -> VoiceLanguageDialog(
            state = state,
            languages = languages,
            onLanguage = playback::setLanguage,
            onVoice = playback::setVoice,
            onSpeechSettings = onSpeechSettings,
            onDismiss = onDismiss,
        )
    }
}

/** Back, the title of the book, stop (while listening), add bookmark and the menu with everything else. */
@Composable
private fun ReaderTopBar(
    title: String,
    canStop: Boolean,
    bookReady: Boolean,
    canChooseVoice: Boolean,
    onBack: () -> Unit,
    onStop: () -> Unit,
    onAddBookmark: () -> Unit,
    onMenuItem: (ReaderDialog) -> Unit,
) {
    var menuVisible by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = Spacing.Small),
        )
        if (canStop) {
            IconButton(onClick = onStop) {
                Icon(painterResource(R.drawable.ic_stop), stringResource(R.string.action_stop))
            }
        }
        IconButton(onClick = onAddBookmark, enabled = bookReady) {
            Icon(painterResource(R.drawable.ic_bookmark), stringResource(R.string.action_add_bookmark))
        }
        Box {
            IconButton(onClick = { menuVisible = true }) {
                Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.menu_more))
            }
            DropdownMenu(expanded = menuVisible, onDismissRequest = { menuVisible = false }) {
                MenuEntry(R.string.menu_go_to_page, bookReady) { menuVisible = false; onMenuItem(ReaderDialog.GO_TO_PAGE) }
                MenuEntry(R.string.menu_search, bookReady) { menuVisible = false; onMenuItem(ReaderDialog.SEARCH) }
                MenuEntry(R.string.menu_bookmarks, bookReady) { menuVisible = false; onMenuItem(ReaderDialog.BOOKMARKS) }
                MenuEntry(R.string.menu_chapters, bookReady) { menuVisible = false; onMenuItem(ReaderDialog.CHAPTERS) }
                MenuEntry(R.string.menu_sleep_timer, bookReady) { menuVisible = false; onMenuItem(ReaderDialog.SLEEP_TIMER) }
                MenuEntry(R.string.voice_and_language, canChooseVoice) { menuVisible = false; onMenuItem(ReaderDialog.VOICE) }
            }
        }
    }
}

@Composable
private fun MenuEntry(@StringRes label: Int, enabled: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = onClick, enabled = enabled)
}

@Composable
private fun ReaderContent(
    state: PlaybackState?,
    readingTime: ReadingTimeEstimator,
    onPreviousPage: () -> Unit,
    onPreviousSentence: () -> Unit,
    onPlayPause: () -> Unit,
    onNextSentence: () -> Unit,
    onNextPage: () -> Unit,
    onSentenceTap: (Int) -> Unit,
    onRateChange: (Float) -> Unit,
    onInstallVoice: () -> Unit,
    onSpeechSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state == null) {
        LoadingIndicator(modifier)
        return
    }
    when (state.status) {
        PlaybackStatus.IDLE, PlaybackStatus.LOADING -> LoadingIndicator(modifier)
        PlaybackStatus.FAILED -> Notice(
            text = stringResource(state.messageRes ?: R.string.error_open_failed),
            modifier = modifier,
        )
        PlaybackStatus.READY, PlaybackStatus.PLAYING -> PlayerContent(
            state = state,
            readingTime = readingTime,
            onPreviousPage = onPreviousPage,
            onPreviousSentence = onPreviousSentence,
            onPlayPause = onPlayPause,
            onNextSentence = onNextSentence,
            onNextPage = onNextPage,
            onSentenceTap = onSentenceTap,
            onRateChange = onRateChange,
            onInstallVoice = onInstallVoice,
            onSpeechSettings = onSpeechSettings,
            modifier = modifier,
        )
    }
}

@Composable
private fun LoadingIndicator(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(Sizes.Spinner))
            Text(stringResource(R.string.reader_loading))
        }
    }
}

@Composable
private fun PlayerContent(
    state: PlaybackState,
    readingTime: ReadingTimeEstimator,
    onPreviousPage: () -> Unit,
    onPreviousSentence: () -> Unit,
    onPlayPause: () -> Unit,
    onNextSentence: () -> Unit,
    onNextPage: () -> Unit,
    onSentenceTap: (Int) -> Unit,
    onRateChange: (Float) -> Unit,
    onInstallVoice: () -> Unit,
    onSpeechSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // These two messages have their own, more helpful notices below.
    val otherMessage = state.messageRes?.takeIf {
        it != R.string.error_voice_missing && it != R.string.reader_text_missing
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Spacing.Medium),
    ) {
        otherMessage?.let { Notice(text = stringResource(it)) }
        if (!state.hasText) {
            Notice(text = stringResource(R.string.reader_text_missing))
        }
        if (state.languageSupport != LanguageSupport.AVAILABLE) {
            VoiceMissingNotice(onInstallVoice = onInstallVoice, onSpeechSettings = onSpeechSettings)
        }
        Surface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            PageText(
                state = state,
                onCharacterTap = onSentenceTap,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(Spacing.Large),
            )
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = Spacing.Large),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = Spacing.Large, vertical = Spacing.Medium),
                verticalArrangement = Arrangement.spacedBy(Spacing.Small),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.page_label, state.pageIndex + 1, state.pageCount),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    state.languageTag?.let {
                        Text(
                            text = stringResource(R.string.reader_language, languageLabel(it)),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                state.remainingChars()
                    ?.let { readingTime.remainingMillis(it, state.languageTag, state.speechRate) }
                    ?.let {
                        Text(
                            text = remainingTimeText(it),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                state.sleepTimerEndsAt?.let { SleepTimerLabel(endsAt = it) }
                SpeedControl(rate = state.speechRate, onRateChange = onRateChange)
                TransportControls(
                    playing = state.status == PlaybackStatus.PLAYING,
                    onPreviousPage = onPreviousPage,
                    onPreviousSentence = onPreviousSentence,
                    onPlayPause = onPlayPause,
                    onNextSentence = onNextSentence,
                    onNextPage = onNextPage,
                )
            }
        }
    }
}

/** A message in an error-colored card. */
@Composable
private fun Notice(
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(Spacing.Medium),
        )
    }
}

@Composable
private fun VoiceMissingNotice(
    onInstallVoice: () -> Unit,
    onSpeechSettings: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Column(
            modifier = Modifier.padding(Spacing.Medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.Small),
        ) {
            Text(
                text = stringResource(R.string.error_voice_missing),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Small)) {
                OutlinedButton(onClick = onInstallVoice) { Text(stringResource(R.string.voice_install)) }
                OutlinedButton(onClick = onSpeechSettings) { Text(stringResource(R.string.voice_settings)) }
            }
        }
    }
}

/** How long the sleep timer still has, in whole minutes (a started minute counts), refreshed with the timer's own check. */
@Composable
private fun SleepTimerLabel(endsAt: Long) {
    val resources = LocalContext.current.resources
    val refreshMs = resources.getInteger(R.integer.sleep_timer_check_ms).toLong()
    val minuteMs = TimeUnit.MINUTES.toMillis(1)
    val minutes by produceState(initialValue = remainingMinutes(endsAt, minuteMs), endsAt) {
        while (true) {
            value = remainingMinutes(endsAt, minuteMs)
            delay(refreshMs)
        }
    }
    Text(
        text = stringResource(R.string.sleep_remaining, minutes),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.tertiary,
    )
}

private fun remainingMinutes(endsAt: Long, minuteMs: Long): Int {
    val left = (endsAt - SystemClock.elapsedRealtime()).coerceAtLeast(0)
    return ((left + minuteMs - 1) / minuteMs).toInt()
}
