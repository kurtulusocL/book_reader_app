package com.kurtulusocl.bookreader.plaintext

/**
 * Finds the paragraphs of a plain text file. Many text books are hard wrapped (a line break at the end of
 * every printed line) with a blank line between paragraphs; then the lines of a paragraph are joined.
 * A file with almost no blank lines is taken to hold one paragraph per line.
 *
 * @param minBlankLinePercent the share of blank lines from which the file counts as hard wrapped.
 */
internal class PlainTextParser(private val minBlankLinePercent: Int) {

    init {
        require(minBlankLinePercent in 0..100) { "minBlankLinePercent must be between 0 and 100" }
    }

    fun paragraphs(text: String): List<String> {
        val lines = text
            .replace(INVISIBLE_CHARS, "")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
            .map { WHITESPACE_RUN.replace(it, " ").trim() }
        if (lines.isEmpty()) return emptyList()

        val blankLines = lines.count { it.isEmpty() }
        val hardWrapped = blankLines.toLong() * PERCENT >= lines.size.toLong() * minBlankLinePercent
        if (!hardWrapped) return lines.filter { it.isNotEmpty() }

        val paragraphs = ArrayList<String>()
        val current = StringBuilder()
        for (line in lines) {
            if (line.isEmpty()) {
                if (current.isNotEmpty()) {
                    paragraphs += current.toString()
                    current.clear()
                }
                continue
            }
            appendLine(current, line)
        }
        if (current.isNotEmpty()) paragraphs += current.toString()
        return paragraphs
    }

    /** Joins [line] to the paragraph; a word split with a hyphen at the end of the previous line is made whole again. */
    private fun appendLine(paragraph: StringBuilder, line: String) {
        if (paragraph.isEmpty()) {
            paragraph.append(line)
            return
        }
        val splitWord = paragraph.length >= 2 &&
            paragraph.last() == '-' &&
            paragraph[paragraph.length - 2].isLetter() &&
            line.first().isLowerCase()
        if (splitWord) {
            paragraph.setLength(paragraph.length - 1)
        } else {
            paragraph.append(' ')
        }
        paragraph.append(line)
    }

    private companion object {
        const val PERCENT = 100
        val INVISIBLE_CHARS = Regex("[\\u00AD\\u200B\\uFEFF]")
        val WHITESPACE_RUN = Regex("[ \\t\\u00A0]+")
    }
}
