package com.kurtulusocl.bookreader.language

import com.kurtulusocl.bookreader.text.BookSession

/**
 * Finds the language of a book by reading a few pages spread over it and handing their text to the
 * [detector]. Pages with almost no text (covers, blank pages) are skipped.
 */
class BookLanguageResolver(
    private val detector: LanguageDetector,
    private val samplePages: Int,
    private val minPageChars: Int,
    private val maxPageScan: Int,
    private val maxCharsPerPage: Int,
) {

    /** The language tag of the book, or null when it cannot be told. */
    suspend fun resolve(session: BookSession): String? {
        val pageCount = session.pageCount
        if (pageCount <= 0) return null

        val sample = StringBuilder()
        val visited = HashSet<Int>()
        for (position in 1..samplePages) {
            val start = pageCount * position / (samplePages + 1)
            val text = firstUsablePage(session, start, visited) ?: continue
            sample.append(text.take(maxCharsPerPage)).append(' ')
        }
        return detector.detect(sample.toString())
    }

    private suspend fun firstUsablePage(session: BookSession, start: Int, visited: MutableSet<Int>): String? {
        val last = minOf(session.pageCount - 1, start + maxPageScan)
        for (index in start..last) {
            if (!visited.add(index)) continue
            val text = session.pageText(index)
            if (text.length >= minPageChars) return text
        }
        return null
    }
}
