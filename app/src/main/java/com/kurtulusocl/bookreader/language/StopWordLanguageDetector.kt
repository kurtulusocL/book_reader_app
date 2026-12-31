package com.kurtulusocl.bookreader.language

import java.util.Locale

/**
 * Detects the language by counting how many words of a text are among the most common words of each
 * language. It works offline, needs no library and is reliable for ordinary prose of a few hundred words.
 *
 * @param minWords fewer words than this and no language is guessed.
 * @param minStopWordPercent the winner must reach at least this percentage of common words.
 */
class StopWordLanguageDetector(
    private val profiles: List<LanguageProfile>,
    private val minWords: Int,
    private val minStopWordPercent: Int,
) : LanguageDetector {

    override fun detect(text: String): String? {
        val words = tokenize(text)
        if (words.size < minWords) return null

        var bestTag: String? = null
        var bestRatio = 0.0
        for (profile in profiles) {
            val hits = words.count { it in profile.stopWords }
            val ratio = hits.toDouble() / words.size
            if (ratio > bestRatio) {
                bestRatio = ratio
                bestTag = profile.tag
            }
        }
        return if (bestRatio * PERCENT >= minStopWordPercent) bestTag else null
    }

    /** Lower-cases the text; the Turkish dotted capital İ is replaced first so it becomes a plain "i". */
    private fun tokenize(text: String): List<String> =
        text.replace('İ', 'i')
            .lowercase(Locale.ROOT)
            .split(NON_LETTERS)
            .filter { it.isNotEmpty() }

    private companion object {
        val NON_LETTERS = Regex("[^\\p{L}]+")
        const val PERCENT = 100
    }
}
