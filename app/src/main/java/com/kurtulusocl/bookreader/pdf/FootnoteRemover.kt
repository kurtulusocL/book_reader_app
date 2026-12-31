package com.kurtulusocl.bookreader.pdf

/**
 * Takes the footnotes off the bottom of a PDF page.
 *
 * The lines of the last [maxPagePercent] percent of the page are searched for one that starts like a footnote
 * (a number, a superscript number or a symbol such as * or †). It is taken for a footnote only when the text above
 * it holds the same mark right after a word, as in "...as shown.3". Everything from that line to the end of the
 * page is dropped, and the marks are removed from the text above, so they are not read as stray numbers.
 *
 * This is a guess made from the text alone, because the text of a PDF does not say which lines are footnotes.
 */
class FootnoteRemover(private val maxPagePercent: Int) {

    init {
        require(maxPagePercent in 1..100) { "maxPagePercent must be between 1 and 100" }
    }

    fun remove(lines: List<String>): List<String> {
        val filled = lines.indices.filter { lines[it].isNotEmpty() }
        if (filled.size < MIN_LINES) return lines
        val zoneSize = (filled.size * maxPagePercent / 100).coerceAtLeast(1)
        for (index in filled.takeLast(zoneSize)) {
            val marker = markerOf(lines[index]) ?: continue
            val body = lines.subList(0, index).map(::withPlainDigits)
            if (body.none { references(it, marker) }) continue
            return stripReferences(body, markersOf(lines.subList(index, lines.size)))
        }
        return lines
    }

    private fun markerOf(line: String): String? {
        val match = MARKER.find(line) ?: return null
        return withPlainDigits(match.groups[SYMBOL_GROUP]?.value ?: match.groups[DIGIT_GROUP]?.value ?: return null)
    }

    private fun markersOf(lines: List<String>): Set<String> =
        lines.mapNotNull { markerOf(it) }.toSet()

    private fun references(line: String, marker: String): Boolean = referenceTo(marker).containsMatchIn(line)

    private fun stripReferences(body: List<String>, markers: Set<String>): List<String> {
        val patterns = markers.map(::referenceTo)
        return body.map { line -> patterns.fold(line) { text, pattern -> text.replace(pattern, "") } }
    }

    /** The mark of a footnote as it stands in the text: right after a word or a punctuation mark, not inside a number. */
    private fun referenceTo(marker: String): Regex {
        val following = if (marker.first().isDigit()) "(?!\\d)" else "(?![*†‡§¶])"
        return Regex("(?<=[\\p{L}.,;:!?)\"”’'»\\]])" + Regex.escape(marker) + following)
    }

    private fun withPlainDigits(text: String): String {
        if (text.none { it in SUPERSCRIPTS }) return text
        return buildString(text.length) { text.forEach { append(SUPERSCRIPT_TO_DIGIT[it] ?: it) } }
    }

    private companion object {
        /** A footnote needs at least one line of text and one line of footnote. */
        const val MIN_LINES = 2
        const val SYMBOL_GROUP = 1
        const val DIGIT_GROUP = 2

        const val SUPERSCRIPTS = "⁰¹²³⁴⁵⁶⁷⁸⁹"
        val SUPERSCRIPT_TO_DIGIT: Map<Char, Char> = SUPERSCRIPTS.mapIndexed { digit, char ->
            // Superscript digits are not in digit order in Unicode (¹²³ come from Latin-1), so they are listed here by value.
            char to ('0' + digit)
        }.toMap()

        /** A line that starts with a footnote mark followed by the text of the note. */
        val MARKER = Regex("^(?:([⁰¹²³⁴⁵⁶⁷⁸⁹]+|[*†‡§¶]+)\\s*[.):]?\\s*|(\\d{1,3})(?:[.):]\\s*|\\s+))(?=\\S)")
    }
}
