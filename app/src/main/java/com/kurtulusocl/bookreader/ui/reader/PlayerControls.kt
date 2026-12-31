package com.kurtulusocl.bookreader.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.kurtulusocl.bookreader.R
import com.kurtulusocl.bookreader.ui.theme.Sizes

/** Previous page, previous sentence, play or pause, next sentence and next page. */
@Composable
fun TransportControls(
    playing: Boolean,
    onPreviousPage: () -> Unit,
    onPreviousSentence: () -> Unit,
    onPlayPause: () -> Unit,
    onNextSentence: () -> Unit,
    onNextPage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalIconButton(onClick = onPreviousPage) {
            Icon(painterResource(R.drawable.ic_first_page), stringResource(R.string.action_previous_page))
        }
        IconButton(onClick = onPreviousSentence) {
            Icon(painterResource(R.drawable.ic_skip_previous), stringResource(R.string.action_previous_sentence))
        }
        FilledIconButton(onClick = onPlayPause, modifier = Modifier.size(Sizes.PlayButton)) {
            Icon(
                painter = painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
                contentDescription = stringResource(if (playing) R.string.action_pause else R.string.action_play),
                modifier = Modifier.size(Sizes.PlayIcon),
            )
        }
        IconButton(onClick = onNextSentence) {
            Icon(painterResource(R.drawable.ic_skip_next), stringResource(R.string.action_next_sentence))
        }
        FilledTonalIconButton(onClick = onNextPage) {
            Icon(painterResource(R.drawable.ic_last_page), stringResource(R.string.action_next_page))
        }
    }
}
