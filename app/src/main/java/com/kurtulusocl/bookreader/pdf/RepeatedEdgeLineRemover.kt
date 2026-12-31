package com.kurtulusocl.bookreader.pdf

/**
 * Finds the running headers and footers of a PDF page: a line among the first or last [edgeLines] lines of the
 * page that also stands among the edge lines of at least [minRepeats] of the neighbouring pages.
 *
 * Digits are ignored when lines are compared, so "Chapter One 12" and "Chapter One 13" are the same line.
 * A line longer than [maxLineChars] is never taken for a header or footer.
 *
 * @param neighbourRadius how many pages on either side of a page count as its neighbours.
 */
class RepeatedEdgeLineRemover(
    private val edgeLines: Int,
    val neighbourRadius: Int,
    private val minRepeats: Int,
    private val maxLineChars: Int,
) {

    init {
        require(edgeLines >= 1) { "edgeLines must be at least 1" }
        require(neighbourRadius >= 1) { "neighbourRadius must be at least 1" }
        require(minRepeats >= 1) { "minRepeats must be at least 1" }
        require(maxLineChars >= 1) { "maxLineChars must be at least 1" }
    }

    /** Returns the lines of a page without its headers and footers; [neighbours] holds the lines of the pages around it. */
    fun remove(lines: List<String>, neighbours: List<List<String>>): List<String> {
        val edgeIndexes = edgeIndexes(lines)
        if (edgeIndexes.isEmpty() || neighbours.size < minRepeats) return lines
        val neighbourKeys = neighbours.map { keysOf(it) }
        val dropped = edgeIndexes.filter { index ->
            val key = keyOf(lines[index])
            key != null && neighbourKeys.count { key in it } >= minRepeats
        }.toSet()
        if (dropped.isEmpty()) return lines
        return lines.filterIndexed { index, _ -> index !in dropped }
    }

    private fun keysOf(lines: List<String>): Set<String> =
        edgeIndexes(lines).mapNotNull { keyOf(lines[it]) }.toSet()

    /** Indexes of the first and the last [edgeLines] lines that are not empty. */
    private fun edgeIndexes(lines: List<String>): Set<Int> {
        val filled = lines.indices.filter { lines[it].isNotEmpty() }
        return (filled.take(edgeLines) + filled.takeLast(edgeLines)).toSet()
    }

    private fun keyOf(line: String): String? {
        if (line.length > maxLineChars) return null
        val key = line.lowercase().replace(DIGIT_RUN, "#").replace(WHITESPACE_RUN, " ").trim()
        return key.ifEmpty { null }
    }

    private companion object {
        val DIGIT_RUN = Regex("\\d+")
        val WHITESPACE_RUN = Regex("\\s+")
    }
}
