package com.kurtulusocl.bookreader.ui.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.kurtulusocl.bookreader.R
import com.kurtulusocl.bookreader.text.Chapter
import com.kurtulusocl.bookreader.ui.theme.Sizes
import com.kurtulusocl.bookreader.ui.theme.Spacing

private const val TITLE_MAX_LINES = 2

/** The table of contents of the open book; choosing a chapter goes to the page where it starts. */
@Composable
fun ChaptersDialog(
    load: suspend () -> List<Chapter>,
    onSelect: (Chapter) -> Unit,
    onDismiss: () -> Unit,
) {
    var chapters by remember { mutableStateOf<List<Chapter>?>(null) }
    LaunchedEffect(Unit) { chapters = load() }
    val maxIndentLevels = LocalContext.current.resources.getInteger(R.integer.chapter_max_indent_levels)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.menu_chapters)) },
        text = {
            val list = chapters
            when {
                list == null -> CircularProgressIndicator(modifier = Modifier.size(Sizes.Spinner))
                list.isEmpty() -> Text(stringResource(R.string.chapters_empty))
                else -> LazyColumn {
                    itemsIndexed(list) { _, chapter ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(chapter) }
                                .padding(
                                    start = Spacing.Large * minOf(chapter.level, maxIndentLevels),
                                    top = Spacing.Small,
                                    bottom = Spacing.Small,
                                ),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = chapter.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = TITLE_MAX_LINES,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = (chapter.pageIndex + 1).toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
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
