package com.kurtulusocl.bookreader.ui.reader

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import com.kurtulusocl.bookreader.R
import com.kurtulusocl.bookreader.speech.PlaybackState
import com.kurtulusocl.bookreader.speech.PlaybackStatus

private val SCROLL_MARGIN = 48.dp

/**
 * The text of the page with the sentence being read highlighted; the page scrolls along while it is read.
 * Touching a character reports its place in the page text through [onCharacterTap].
 */
@Composable
fun PageText(
    state: PlaybackState,
    onCharacterTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val highlight = MaterialTheme.colorScheme.primaryContainer
    val emptyPageText = stringResource(R.string.reader_page_empty)
    val shownText = state.pageText.ifEmpty { emptyPageText }

    val annotated = remember(shownText, state.sentenceStart, state.sentenceEnd, highlight) {
        buildAnnotatedString {
            append(shownText)
            val hasSentence = state.pageText.isNotEmpty() &&
                state.sentenceStart in 0 until state.sentenceEnd &&
                state.sentenceEnd <= shownText.length
            if (hasSentence) {
                addStyle(SpanStyle(background = highlight), state.sentenceStart, state.sentenceEnd)
            }
        }
    }

    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val marginPx = with(LocalDensity.current) { SCROLL_MARGIN.toPx() }

    LaunchedEffect(state.pageIndex) { scrollState.scrollTo(0) }
    LaunchedEffect(state.sentenceStart, layout, state.status) {
        val result = layout ?: return@LaunchedEffect
        val inRange = state.sentenceStart in 0 until shownText.length
        if (state.status != PlaybackStatus.PLAYING || !inRange) return@LaunchedEffect
        val line = result.getLineForOffset(state.sentenceStart)
        scrollState.animateScrollTo((result.getLineTop(line) - marginPx).toInt().coerceAtLeast(0))
    }

    Text(
        text = annotated,
        modifier = modifier
            .verticalScroll(scrollState)
            .pointerInput(state.pageText) {
                if (state.pageText.isEmpty()) return@pointerInput
                detectTapGestures { position -> layout?.let { onCharacterTap(it.getOffsetForPosition(position)) } }
            },
        onTextLayout = { layout = it },
    )
}
