package com.kurtulusocl.bookreader.epub

import android.text.Html

/** Turns the XHTML of an EPUB chapter into plain paragraphs. */
internal class HtmlTextExtractor {

    /** The paragraphs of the text of the document, in reading order; no empty paragraph. */
    fun paragraphs(html: String): List<String> {
        var text = HEAD_AND_NON_TEXT.replace(html, " ")
        text = COMMENT.replace(text, " ")
        text = BREAKING_TAG.replace(text, PARAGRAPH_MARK.toString())
        text = TAG.replace(text, "")
        return decode(text)
            .split(PARAGRAPH_MARK)
            .map { collapse(it) }
            .filter { it.isNotEmpty() }
    }

    /** Replaces entities such as `&amp;` and `&#8217;` with the characters they stand for. */
    fun decode(text: String): String =
        if ('&' in text) Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY).toString() else text

    /** One line of text: runs of white space (including no-break spaces) become one space. */
    fun collapse(text: String): String = WHITESPACE.replace(text, " ").trim()

    private companion object {
        /** A character that cannot occur in the text, used to mark where a paragraph ends. */
        const val PARAGRAPH_MARK = '\uE000'

        val HEAD_AND_NON_TEXT = Regex("(?is)<(head|script|style|svg|math)\\b.*?</\\1\\s*>")
        val COMMENT = Regex("(?s)<!--.*?-->")
        val BREAKING_TAG = Regex(
            "(?i)</?(p|div|h[1-6]|li|tr|blockquote|section|article|pre|ul|ol|table|dd|dt|figure|figcaption|aside|header|footer|body)\\b[^>]*>" +
                "|<br\\b[^>]*>|<hr\\b[^>]*>",
        )
        val TAG = Regex("<[^>]+>")
        val WHITESPACE = Regex("[\\s\\u00A0]+")
    }
}
