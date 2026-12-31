package com.kurtulusocl.bookreader.speech

import java.text.BreakIterator
import java.util.Locale

/**
 * Cuts the text of a page into sentences. Speaking sentence by sentence gives the voice natural
 * phrasing, lets the screen highlight what is being read, and lets reading resume at a sentence.
 *
 * @param maxChunkChars a sentence longer than this is cut at spaces into pieces that are spoken one by one.
 */
class SentenceSplitter(private val maxChunkChars: Int) {

    fun split(pageText: String, locale: Locale): List<Sentence> {
        val sentences = ArrayList<Sentence>()
        val iterator = BreakIterator.getSentenceInstance(locale)
        var paragraphStart = 0
        while (true) {
            val separator = pageText.indexOf(PARAGRAPH_SEPARATOR, paragraphStart)
            val paragraphEnd = if (separator < 0) pageText.length else separator
            addParagraph(pageText, paragraphStart, paragraphEnd, iterator, sentences)
            if (separator < 0) break
            paragraphStart = separator + PARAGRAPH_SEPARATOR.length
        }
        return sentences
    }

    private fun addParagraph(
        text: String,
        from: Int,
        to: Int,
        iterator: BreakIterator,
        into: MutableList<Sentence>,
    ) {
        if (from >= to) return
        val sizeBefore = into.size
        iterator.setText(text.substring(from, to))
        var start = iterator.first()
        var end = iterator.next()
        while (end != BreakIterator.DONE) {
            addSentence(text, from + start, from + end, into)
            start = end
            end = iterator.next()
        }
        if (into.size > sizeBefore) {
            val last = into.removeAt(into.lastIndex)
            into.add(last.copy(endsParagraph = true))
        }
    }

    private fun addSentence(text: String, rawStart: Int, rawEnd: Int, into: MutableList<Sentence>) {
        var start = rawStart
        var end = rawEnd
        while (start < end && text[start].isWhitespace()) start++
        while (end > start && text[end - 1].isWhitespace()) end--

        var pieceStart = start
        while (pieceStart < end) {
            val pieceEnd = pieceEnd(text, pieceStart, end)
            val piece = text.substring(pieceStart, pieceEnd)
            // A piece without any letter or digit (for example "***") has nothing to say.
            if (piece.any { it.isLetterOrDigit() }) {
                into.add(Sentence(start = pieceStart, end = pieceEnd, text = piece, endsParagraph = false))
            }
            pieceStart = pieceEnd
            while (pieceStart < end && text[pieceStart].isWhitespace()) pieceStart++
        }
    }

    private fun pieceEnd(text: String, start: Int, end: Int): Int {
        if (end - start <= maxChunkChars) return end
        val limit = start + maxChunkChars
        val space = text.lastIndexOf(' ', limit)
        return if (space > start) space else limit
    }

    private companion object {
        const val PARAGRAPH_SEPARATOR = "\n\n"
    }
}
