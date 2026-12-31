package com.kurtulusocl.bookreader.text

/** Takes web addresses (http://, https://, ftp:// and www.) out of text, so they are not read letter by letter. */
class UrlRemover {

    /** Returns [text] without web addresses; a paragraph that held nothing else disappears. */
    fun remove(text: String): String {
        if (!URL.containsMatchIn(text)) return text
        return text.split(PARAGRAPH_SEPARATOR)
            .map(::removeFromParagraph)
            .filter { it.isNotEmpty() }
            .joinToString(PARAGRAPH_SEPARATOR)
    }

    private fun removeFromParagraph(paragraph: String): String {
        if (!URL.containsMatchIn(paragraph)) return paragraph
        return paragraph
            .replace(URL) { match -> match.value.takeLastWhile { it in TRAILING_PUNCTUATION } }
            .replace(EMPTY_BRACKETS, "")
            .replace(SPACE_RUN, " ")
            .replace(SPACE_BEFORE_CLOSING, "$1")
            .replace(SPACE_AFTER_OPENING, "$1")
            .trim()
    }

    private companion object {
        const val PARAGRAPH_SEPARATOR = "\n\n"

        /** The characters at the end of an address that belong to the sentence around it, not to the address. */
        const val TRAILING_PUNCTUATION = ".,;:!?)]}'\"”’»"

        val URL = Regex("(?i)\\b(?:https?://|ftp://|www\\.)\\S+")
        val EMPTY_BRACKETS = Regex("\\(\\s*\\)|\\[\\s*\\]")
        val SPACE_RUN = Regex("[ \\t]{2,}")
        val SPACE_BEFORE_CLOSING = Regex("[ \\t]+([,.;:!?)\\]}])")
        val SPACE_AFTER_OPENING = Regex("([(\\[{])[ \\t]+")
    }
}
