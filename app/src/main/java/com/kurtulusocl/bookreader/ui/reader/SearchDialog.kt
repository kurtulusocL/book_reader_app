package com.kurtulusocl.bookreader.ui.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import com.kurtulusocl.bookreader.R
import com.kurtulusocl.bookreader.data.SearchHit
import com.kurtulusocl.bookreader.ui.theme.Spacing
import kotlinx.coroutines.launch

private const val SNIPPET_MAX_LINES = 3

/**
 * Searches the whole book for what the user types and lists the matches; choosing one goes to that place.
 * The search stops by itself when the dialog is closed.
 *
 * @param search runs the search; it calls the progress callback after every page.
 */
@Composable
fun SearchDialog(
    minQueryChars: Int,
    maxResults: Int,
    search: suspend (query: String, onProgress: (done: Int, total: Int) -> Unit) -> List<SearchHit>,
    onSelect: (SearchHit) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var results by remember { mutableStateOf<List<SearchHit>?>(null) }
    val scope = rememberCoroutineScope()
    val tooShort = query.trim().length < minQueryChars
    val searching = progress != null

    fun start() {
        if (tooShort || searching) return
        results = null
        progress = 0 to 0
        scope.launch {
            try {
                results = search(query) { done, total -> progress = done to total }
            } finally {
                progress = null
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.menu_search)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.action_search)) },
                    supportingText = if (query.isNotBlank() && tooShort) {
                        { Text(stringResource(R.string.search_too_short, minQueryChars)) }
                    } else {
                        null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { start() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                progress?.let { (done, total) ->
                    Text(
                        text = stringResource(R.string.search_progress, done, total),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    LinearProgressIndicator(
                        progress = { if (total == 0) 0f else done.toFloat() / total },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                results?.let { hits ->
                    if (hits.isEmpty()) {
                        Text(stringResource(R.string.search_no_results))
                    } else {
                        if (hits.size >= maxResults) {
                            Text(
                                text = stringResource(R.string.search_limit, maxResults),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        LazyColumn {
                            itemsIndexed(hits) { _, hit ->
                                PlaceRow(
                                    title = stringResource(R.string.page_short, hit.pageIndex + 1),
                                    text = hit.snippet,
                                    maxLines = SNIPPET_MAX_LINES,
                                    onClick = { onSelect(hit) },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = ::start, enabled = !tooShort && !searching) {
                Text(stringResource(R.string.action_search))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}

/** A row of a list of places in the book: the page and a few words from it. */
@Composable
internal fun PlaceRow(
    title: String,
    text: String,
    maxLines: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = Spacing.Small),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
