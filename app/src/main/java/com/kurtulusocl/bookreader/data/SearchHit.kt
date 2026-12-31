package com.kurtulusocl.bookreader.data

/**
 * One place where the searched text was found.
 *
 * @property charOffset character in the page where the match starts.
 * @property snippet the text around the match.
 */
data class SearchHit(
    val pageIndex: Int,
    val charOffset: Int,
    val snippet: String,
)
