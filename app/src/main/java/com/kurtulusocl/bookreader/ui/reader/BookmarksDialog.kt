package com.kurtulusocl.bookreader.ui.reader

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.kurtulusocl.bookreader.R
import com.kurtulusocl.bookreader.data.Bookmark

private const val SNIPPET_MAX_LINES = 2

/** The bookmarks of the open book; choosing one goes to that sentence, the bin removes it. */
@Composable
fun BookmarksDialog(
    bookmarks: List<Bookmark>,
    onSelect: (Bookmark) -> Unit,
    onDelete: (Bookmark) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.menu_bookmarks)) },
        text = {
            if (bookmarks.isEmpty()) {
                Text(stringResource(R.string.bookmarks_empty))
            } else {
                LazyColumn {
                    items(bookmarks, key = { it.id }) { bookmark ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PlaceRow(
                                title = stringResource(R.string.page_short, bookmark.pageIndex + 1),
                                text = bookmark.snippet,
                                maxLines = SNIPPET_MAX_LINES,
                                onClick = { onSelect(bookmark) },
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { onDelete(bookmark) }) {
                                Icon(
                                    painterResource(R.drawable.ic_delete),
                                    stringResource(R.string.bookmark_delete),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}
