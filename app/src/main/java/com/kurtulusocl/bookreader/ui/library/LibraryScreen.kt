package com.kurtulusocl.bookreader.ui.library

import com.kurtulusocl.bookreader.Incoming
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kurtulusocl.bookreader.R
import com.kurtulusocl.bookreader.search.LetterFolding
import com.kurtulusocl.bookreader.data.Book
import com.kurtulusocl.bookreader.data.BookFormat
import com.kurtulusocl.bookreader.data.BookRepository
import com.kurtulusocl.bookreader.settings.AppSettings
import com.kurtulusocl.bookreader.settings.LibraryFilter
import com.kurtulusocl.bookreader.settings.LibrarySort
import com.kurtulusocl.bookreader.settings.LibraryView
import com.kurtulusocl.bookreader.speech.PlaybackController
import com.kurtulusocl.bookreader.speech.PlaybackStatus
import com.kurtulusocl.bookreader.speech.ReadingTimeEstimator
import com.kurtulusocl.bookreader.ui.remainingChars
import com.kurtulusocl.bookreader.ui.remainingTimeText
import com.kurtulusocl.bookreader.ui.theme.Sizes
import com.kurtulusocl.bookreader.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private const val TITLE_MAX_LINES = 2
private const val COVER_SCRIM_ALPHA = 0.8f

private val sortOptions = listOf(
    LibrarySort.LAST_OPENED to R.string.library_sort_last_opened,
    LibrarySort.ADDED to R.string.library_sort_added,
    LibrarySort.NAME to R.string.library_sort_name,
    LibrarySort.AUTHOR to R.string.library_sort_author,
)

private val filterOptions = listOf(
    LibraryFilter.ALL to R.string.library_filter_all,
    LibraryFilter.READING to R.string.library_filter_reading,
    LibraryFilter.FINISHED to R.string.library_filter_finished,
)

/**
 * The library. With books it lists them, in the order the user chose (the most recently listened to first at the
 * start), with a search box and a filter; without books it only offers to add a book (PDF, EPUB or text). The "make sure it is not already added" warning is shown only when books exist.
 * A book file that another app sent ([incomingBook]) is added at once, unless the library holds one with the same name;
 * shared text is added as a book of its own.
 */
@Composable
fun LibraryScreen(
    repository: BookRepository,
    playback: PlaybackController,
    settings: AppSettings,
    readingTime: ReadingTimeEstimator,
    onOpenBook: (String) -> Unit,
    onOpenSettings: () -> Unit,
    incomingBook: Incoming? = null,
    onIncomingBookHandled: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val linkMaxExtraChars = integerResource(R.integer.shared_link_max_extra_chars)
    val controller = remember(repository, playback, linkMaxExtraChars) {
        LibraryController(repository, playback, scope, linkMaxExtraChars)
    }
    val playbackState by playback.state.collectAsState()
    val playingBookId = playbackState.bookId.takeIf { playbackState.status == PlaybackStatus.PLAYING }
    val books: List<Book>? by remember(repository) { repository.observeBooks() }.collectAsState(initial = null)
    val library = books
    val view by settings.libraryView.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(incomingBook) {
        incomingBook?.let {
            controller.receive(it)
            onIncomingBookHandled()
        }
    }

    var warningVisible by rememberSaveable { mutableStateOf(false) }
    var bookToDelete by remember { mutableStateOf<Book?>(null) }
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = controller::addBook,
    )

    fun launchPicker() {
        picker.launch(BookFormat.PICKER_MIME_TYPES)
    }

    fun requestAdd() {
        if (library.isNullOrEmpty()) {
            launchPicker()
        } else {
            warningVisible = true
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.Large),
        verticalArrangement = Arrangement.spacedBy(Spacing.Medium),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Spacing.Large),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onOpenSettings) {
                Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings_title))
            }
        }
        when {
            library == null -> Unit
            library.isEmpty() -> EmptyLibrary(
                importState = controller.importState,
                onAdd = { requestAdd() },
                modifier = Modifier.weight(1f),
            )
            else -> BookList(
                books = library,
                view = view,
                query = query,
                readingTime = readingTime,
                coverFileOf = repository::coverFile,
                playingBookId = playingBookId,
                importState = controller.importState,
                onQueryChange = { query = it },
                onViewChange = settings::setLibraryView,
                onAdd = { requestAdd() },
                onOpen = onOpenBook,
                onSetFinished = controller::setFinished,
                onDelete = { bookToDelete = it },
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (warningVisible) {
        AddBookWarningDialog(
            onConfirm = {
                warningVisible = false
                launchPicker()
            },
            onDismiss = { warningVisible = false },
        )
    }

    bookToDelete?.let { book ->
        DeleteBookDialog(
            bookName = book.displayName,
            onConfirm = {
                bookToDelete = null
                controller.deleteBook(book.id)
            },
            onDismiss = { bookToDelete = null },
        )
    }
}

@Composable
private fun EmptyLibrary(
    importState: ImportState,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.Large, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier
                .size(Sizes.EmptyIllustration)
                .background(colorResource(R.color.logo_background), CircleShape),
        )
        Text(
            text = stringResource(R.string.library_empty),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        ImportStatus(importState)
        AddBookButton(
            text = stringResource(R.string.library_select_book),
            enabled = importState !is ImportState.Importing,
            onClick = onAdd,
            modifier = Modifier.padding(bottom = Spacing.Large),
        )
    }
}

@Composable
private fun BookList(
    books: List<Book>,
    view: LibraryView,
    query: String,
    readingTime: ReadingTimeEstimator,
    coverFileOf: (String) -> File,
    playingBookId: String?,
    importState: ImportState,
    onQueryChange: (String) -> Unit,
    onViewChange: (LibraryView) -> Unit,
    onAdd: () -> Unit,
    onOpen: (String) -> Unit,
    onSetFinished: (String, Boolean) -> Unit,
    onDelete: (Book) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = Locale.getDefault()
    val textResources = LocalContext.current.resources
    val folding = remember(textResources) { LetterFolding.load(textResources) }
    val shown = remember(books, view, query, folding) { books.arranged(view, query, locale, folding) }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Spacing.Medium),
    ) {
        LibraryControls(
            query = query,
            view = view,
            onQueryChange = onQueryChange,
            onViewChange = onViewChange,
        )
        if (shown.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.library_no_match),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.Small),
            ) {
                items(shown, key = { it.id }) { book ->
                    BookItem(
                        book = book,
                        isPlaying = book.id == playingBookId,
                        readingTime = readingTime,
                        coverFile = if (book.hasCover) coverFileOf(book.id) else null,
                        onOpen = { onOpen(book.id) },
                        onSetFinished = { onSetFinished(book.id, it) },
                        onDelete = { onDelete(book) },
                    )
                }
            }
        }
        ImportStatus(importState)
        AddBookButton(
            text = stringResource(R.string.library_add_book),
            enabled = importState !is ImportState.Importing,
            onClick = onAdd,
            modifier = Modifier.padding(bottom = Spacing.Large),
        )
    }
}

/** The search box with the sort menu, and the filter chips below it. */
@Composable
private fun LibraryControls(
    query: String,
    view: LibraryView,
    onQueryChange: (String) -> Unit,
    onViewChange: (LibraryView) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                placeholder = { Text(stringResource(R.string.library_search_hint)) },
                modifier = Modifier.weight(1f),
            )
            SortMenu(view = view, onViewChange = onViewChange)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Small)) {
            filterOptions.forEach { (filter, label) ->
                FilterChip(
                    selected = view.filter == filter,
                    onClick = { onViewChange(view.copy(filter = filter)) },
                    label = { Text(stringResource(label)) },
                )
            }
        }
    }
}

@Composable
private fun SortMenu(
    view: LibraryView,
    onViewChange: (LibraryView) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.ic_tune), stringResource(R.string.library_sort))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            sortOptions.forEach { (sort, label) ->
                ChoiceMenuItem(label = label, selected = view.sort == sort) {
                    // Names and authors read best from A to Z; dates read best with the newest first.
                    val readsFromAToZ = sort == LibrarySort.NAME || sort == LibrarySort.AUTHOR
                    onViewChange(view.copy(sort = sort, descending = !readsFromAToZ))
                    expanded = false
                }
            }
            HorizontalDivider()
            ChoiceMenuItem(label = R.string.library_sort_ascending, selected = !view.descending) {
                onViewChange(view.copy(descending = false))
                expanded = false
            }
            ChoiceMenuItem(label = R.string.library_sort_descending, selected = view.descending) {
                onViewChange(view.copy(descending = true))
                expanded = false
            }
        }
    }
}

@Composable
private fun ChoiceMenuItem(@StringRes label: Int, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = { RadioButton(selected = selected, onClick = null) },
        onClick = onClick,
    )
}

@Composable
private fun AddBookButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .height(Sizes.ActionButtonHeight),
    ) {
        Icon(painter = painterResource(R.drawable.ic_add), contentDescription = null)
        Spacer(modifier = Modifier.width(Spacing.Small))
        Text(text)
    }
}

@Composable
private fun BookItem(
    book: Book,
    isPlaying: Boolean,
    readingTime: ReadingTimeEstimator,
    coverFile: File?,
    onOpen: () -> Unit,
    onSetFinished: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val languageTag = book.language ?: Locale.getDefault().language
    val remainingMillis = if (book.finished) {
        null
    } else {
        book.remainingChars()?.let { readingTime.remainingMillis(it, languageTag) }
    }
    val progress = (book.resumePageIndex + 1).toFloat() / book.pageCount.coerceAtLeast(1)
    Card(
        onClick = onOpen,
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(Spacing.Medium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
        ) {
            BookCover(name = book.displayName, coverFile = coverFile, isPlaying = isPlaying)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.Tiny),
            ) {
                Text(
                    text = book.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = TITLE_MAX_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
                book.author?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.page_label, book.resumePageIndex + 1, book.pageCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (book.finished) {
                    Text(
                        text = stringResource(R.string.book_finished_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else if (remainingMillis != null) {
                    Text(
                        text = remainingTimeText(remainingMillis),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isPlaying) {
                    Text(
                        text = stringResource(R.string.now_playing),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
            BookMenu(
                finished = book.finished,
                onSetFinished = onSetFinished,
                onDelete = onDelete,
            )
        }
    }
}

/** The ⋮ menu of a book: mark it as finished or as not finished, or delete it. */
@Composable
private fun BookMenu(
    finished: Boolean,
    onSetFinished: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                painter = painterResource(R.drawable.ic_more_vert),
                contentDescription = stringResource(R.string.menu_more),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = {
                    Text(stringResource(if (finished) R.string.book_mark_reading else R.string.book_mark_finished))
                },
                onClick = {
                    expanded = false
                    onSetFinished(!finished)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_delete)) },
                onClick = {
                    expanded = false
                    onDelete()
                },
            )
        }
    }
}

/**
 * The cover picture of the book if it has one, otherwise a cover made of the first letter of the title.
 * While the book is being read an equalizer is shown on it.
 */
@Composable
private fun BookCover(
    name: String,
    coverFile: File?,
    isPlaying: Boolean,
) {
    val picture by produceState<ImageBitmap?>(initialValue = null, coverFile) {
        value = coverFile?.let { file ->
            withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }
        }
    }
    val container = if (isPlaying) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val content = if (isPlaying) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    val initial = name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString()
    Box(
        modifier = Modifier
            .size(Sizes.Cover)
            .clip(MaterialTheme.shapes.large)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        picture?.let { bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (isPlaying) {
                Box(
                    modifier = Modifier.fillMaxSize().background(container.copy(alpha = COVER_SCRIM_ALPHA)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_equalizer), contentDescription = null, tint = content)
                }
            }
            return@Box
        }
        when {
            isPlaying -> Icon(painterResource(R.drawable.ic_equalizer), contentDescription = null, tint = content)
            initial != null -> Text(text = initial, style = MaterialTheme.typography.titleLarge, color = content)
            else -> Icon(painterResource(R.drawable.ic_headphones), contentDescription = null, tint = content)
        }
    }
}

@Composable
private fun ImportStatus(state: ImportState) {
    when (state) {
        ImportState.Idle -> Unit
        ImportState.Importing -> Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(Sizes.Spinner))
            Text(stringResource(R.string.library_importing))
        }
        is ImportState.Failed -> Text(
            text = stringResource(state.messageRes),
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun AddBookWarningDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_book_warning_title)) },
        text = { Text(stringResource(R.string.add_book_warning_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_continue)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun DeleteBookDialog(
    bookName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_book_title)) },
        text = { Text(stringResource(R.string.delete_book_message, bookName)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_delete)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
