package com.kurtulusocl.bookreader.ui.reader

import com.kurtulusocl.bookreader.speech.PlaybackState

private val WHITESPACE = Regex("\\s+")

/** The place a new bookmark marks: where the current sentence starts and its first words. */
data class BookmarkTarget(val charOffset: Int, val snippet: String)

/**
 * The sentence being read (or to be read next), or the start of the page if there is none.
 *
 * @param maxChars how many characters of the sentence the snippet keeps.
 */
fun PlaybackState.bookmarkTarget(maxChars: Int): BookmarkTarget {
    val start = sentenceStart.takeIf { it in 0 until pageText.length } ?: 0
    val end = sentenceEnd.takeIf { it in (start + 1)..pageText.length } ?: pageText.length
    val text = WHITESPACE.replace(pageText.substring(start, end), " ").trim()
    return BookmarkTarget(charOffset = start, snippet = text.take(maxChars))
}
