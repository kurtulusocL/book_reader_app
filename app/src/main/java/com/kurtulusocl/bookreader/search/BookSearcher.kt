package com.kurtulusocl.bookreader.search

import com.kurtulusocl.bookreader.data.SearchHit
import com.kurtulusocl.bookreader.text.BookSession
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Looks for a piece of text in every page of a book, ignoring upper and lower case and the differences [folding]
 * removes (so "ayse" also finds "Ayşe", and the Turkish "I", "İ", "ı" and "i" match each other).
 *
 * @param maxResults the search stops after this many matches.
 * @param snippetRadius how many characters before and after a match are shown in its snippet.
 * @param folding how letters are made comparable.
 */
class BookSearcher(
    private val maxResults: Int,
    private val snippetRadius: Int,
    private val folding: LetterFolding,
) {

    /**
     * @param onProgress called after every page with the number of pages searched and the total.
     * @return matches in reading order; empty for a blank [query].
     */
    suspend fun search(
        session: BookSession,
        query: String,
        onProgress: (done: Int, total: Int) -> Unit,
    ): List<SearchHit> {
        val needle = folding.fold(query.trim())
        if (needle.isEmpty()) return emptyList()
        val hits = ArrayList<SearchHit>()
        val total = session.pageCount
        for (page in 0 until total) {
            currentCoroutineContext().ensureActive()
            collect(session.pageText(page), page, needle, hits)
            onProgress(page + 1, total)
            if (hits.size >= maxResults) break
        }
        return hits
    }

    private fun collect(text: String, page: Int, needle: String, hits: MutableList<SearchHit>) {
        if (text.isEmpty()) return
        val folded = folding.fold(text)
        var from = 0
        while (hits.size < maxResults) {
            val index = folded.indexOf(needle, from)
            if (index < 0) return
            hits += SearchHit(page, index, snippet(text, index, needle.length))
            from = index + needle.length
        }
    }

    private fun snippet(text: String, index: Int, length: Int): String {
        val start = maxOf(0, index - snippetRadius)
        val end = minOf(text.length, index + length + snippetRadius)
        val body = WHITESPACE.replace(text.substring(start, end), " ").trim()
        return (if (start > 0) ELLIPSIS else "") + body + (if (end < text.length) ELLIPSIS else "")
    }

    private companion object {
        const val ELLIPSIS = "…"
        val WHITESPACE = Regex("\\s+")
    }
}
