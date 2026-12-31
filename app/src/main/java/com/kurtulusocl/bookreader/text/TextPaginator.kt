package com.kurtulusocl.bookreader.text

/**
 * Cuts the paragraphs of a book that has no pages of its own (EPUB, plain text) into pages of at most
 * [maxPageChars] characters. A page ends between paragraphs when possible; a paragraph that is longer than
 * a page is cut after a sentence, or at a space.
 */
class TextPaginator(private val maxPageChars: Int) {

    init {
        require(maxPageChars >= MIN_PAGE_CHARS) { "maxPageChars must be at least $MIN_PAGE_CHARS" }
    }

    /** Pages made of [paragraphs]; paragraphs inside a page are separated by a blank line. */
    fun paginate(paragraphs: List<String>): List<String> {
        val pages = ArrayList<String>()
        val current = StringBuilder()

        fun flush() {
            if (current.isNotEmpty()) {
                pages += current.toString()
                current.clear()
            }
        }

        for (paragraph in paragraphs) {
            for (piece in split(paragraph)) {
                val needed = if (current.isEmpty()) piece.length else current.length + SEPARATOR.length + piece.length
                if (current.isNotEmpty() && needed > maxPageChars) flush()
                if (current.isNotEmpty()) current.append(SEPARATOR)
                current.append(piece)
            }
        }
        flush()
        return pages
    }

    /** Pieces of at most [maxPageChars] characters. */
    private fun split(paragraph: String): List<String> {
        if (paragraph.length <= maxPageChars) return listOf(paragraph)
        val pieces = ArrayList<String>()
        var start = 0
        while (paragraph.length - start > maxPageChars) {
            val limit = start + maxPageChars
            val cut = cutPoint(paragraph, start, limit)
            pieces += paragraph.substring(start, cut).trim()
            start = cut
            while (start < paragraph.length && paragraph[start] == ' ') start++
        }
        if (start < paragraph.length) pieces += paragraph.substring(start).trim()
        return pieces.filter { it.isNotEmpty() }
    }

    /** The end of the piece that starts at [start]: after a sentence end in the second half, else at a space, else at [limit]. */
    private fun cutPoint(text: String, start: Int, limit: Int): Int {
        val half = start + maxPageChars / 2
        for (index in limit - 1 downTo half) {
            if (text[index] in SENTENCE_ENDS && index + 1 < text.length && text[index + 1] == ' ') return index + 1
        }
        for (index in limit downTo half) {
            if (index < text.length && text[index] == ' ') return index
        }
        return limit
    }

    private companion object {
        const val MIN_PAGE_CHARS = 200
        const val SEPARATOR = "\n\n"
        const val SENTENCE_ENDS = ".!?…"
    }
}
