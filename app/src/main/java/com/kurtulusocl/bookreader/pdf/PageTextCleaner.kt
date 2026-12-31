package com.kurtulusocl.bookreader.pdf

/**
 * Turns the raw text of a PDF page, which has a line break at the end of every printed line,
 * into readable paragraphs.
 *
 * @param shortLinePercent a line shorter than this percentage of the longest line on the page
 * that ends with sentence punctuation is treated as the last line of a paragraph.
 */
class PageTextCleaner(private val shortLinePercent: Int) {

    init {
        require(shortLinePercent in 1..100) { "shortLinePercent must be between 1 and 100" }
    }

    fun clean(raw: String): String = paragraphs(lines(raw))

    /** The printed lines of a page, tidied one by one; empty lines are kept because they separate paragraphs. */
    fun lines(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw
            .replace(INVISIBLE_CHARS, "")
            .replace(LINE_BREAK, "\n")
            .replace(HYPHENATED_LINE_BREAK, "\$1\$2")
            .split('\n')
            .map { it.replace(WHITESPACE_RUN, " ").trim() }
            .filterNot { PAGE_NUMBER.matches(it) }
    }

    /** Joins the printed [lines] of a page into paragraphs. */
    fun paragraphs(lines: List<String>): String {
        val longestLine = lines.maxOfOrNull { it.length } ?: return ""
        val shortLineLimit = longestLine * shortLinePercent / 100
        val paragraphs = mutableListOf<String>()
        val current = StringBuilder()

        fun flush() {
            if (current.isNotEmpty()) {
                paragraphs += current.toString()
                current.clear()
            }
        }

        for (line in lines) {
            if (line.isEmpty()) {
                flush()
                continue
            }
            if (current.isNotEmpty()) current.append(' ')
            current.append(line)
            if (line.length < shortLineLimit && SENTENCE_END.containsMatchIn(line)) flush()
        }
        flush()
        return paragraphs.joinToString(PARAGRAPH_SEPARATOR)
    }

    private companion object {
        const val PARAGRAPH_SEPARATOR = "\n\n"

        /** Soft hyphen, zero width space and byte order mark. */
        val INVISIBLE_CHARS = Regex("[\\u00AD\\u200B\\uFEFF]")
        val LINE_BREAK = Regex("\\r\\n|\\r")

        /** A word split with a hyphen at the end of a line, such as "multi-\nplication". */
        val HYPHENATED_LINE_BREAK = Regex("(\\p{L})-[ \\t]*\\n[ \\t]*(\\p{Ll})")
        val WHITESPACE_RUN = Regex("[ \\t\\u00A0]+")

        /** A line that only holds a page number. */
        val PAGE_NUMBER = Regex("\\d{1,4}")
        val SENTENCE_END = Regex("[.!?…:;][\"'”’»)\\]]*$")
    }
}
