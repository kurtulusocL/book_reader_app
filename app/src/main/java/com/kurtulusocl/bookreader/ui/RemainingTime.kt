package com.kurtulusocl.bookreader.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.stringResource
import com.kurtulusocl.bookreader.R
import com.kurtulusocl.bookreader.data.Book
import com.kurtulusocl.bookreader.speech.PlaybackState
import java.util.concurrent.TimeUnit

private const val MINUTES_PER_HOUR = 60
private const val HALF = 2

/**
 * Characters left in the book, counted from the sentence being read; null when the length of the book is not known.
 * Pages after the current one are counted at the average length of a page, because a PDF is read page by page.
 */
fun PlaybackState.remainingChars(): Long? {
    if (totalChars <= 0 || pageCount <= 0) return null
    val charsPerPage = totalChars.toDouble() / pageCount
    val leftInPage = (pageText.length - sentenceStart.coerceAtLeast(0)).coerceAtLeast(0)
    return (leftInPage + (pageCount - pageIndex - 1) * charsPerPage).toLong()
}

/** Characters left in the book from where the user stopped; null when the length of the book is not known. */
fun Book.remainingChars(): Long? {
    if (totalChars <= 0 || pageCount <= 0) return null
    val neverRead = resumePageIndex == 0 && resumeCharOffset == 0
    // The page where the user stopped counts as half read.
    val pagesLeft = if (neverRead) pageCount.toDouble() else pageCount - resumePageIndex - 1.0 / HALF
    return (totalChars * pagesLeft / pageCount).toLong().coerceAtLeast(0)
}

/** The time left as a short sentence such as "~2 h 5 min left"; long times are rounded to a few minutes. */
@Composable
fun remainingTimeText(millis: Long): String {
    val roundMinutes = integerResource(R.integer.remaining_time_round_minutes)
    val roundFromMinutes = integerResource(R.integer.remaining_time_round_from_minutes)
    val oneMinute = TimeUnit.MINUTES.toMillis(1)
    if (millis < oneMinute) return stringResource(R.string.remaining_less_than_minute)
    var minutes = ((millis + oneMinute - 1) / oneMinute).toInt()
    if (minutes >= roundFromMinutes) minutes = (minutes + roundMinutes / HALF) / roundMinutes * roundMinutes
    val hours = minutes / MINUTES_PER_HOUR
    val minutesPart = minutes % MINUTES_PER_HOUR
    return when {
        hours == 0 -> stringResource(R.string.remaining_minutes, minutesPart)
        minutesPart == 0 -> stringResource(R.string.remaining_hours_only, hours)
        else -> stringResource(R.string.remaining_hours, hours, minutesPart)
    }
}
