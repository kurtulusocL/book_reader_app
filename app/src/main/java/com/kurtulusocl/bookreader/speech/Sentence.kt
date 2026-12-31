package com.kurtulusocl.bookreader.speech

/**
 * A piece of a page that is spoken as one unit.
 *
 * @property start first character of the sentence in the page text.
 * @property end character after the last one of the sentence in the page text.
 * @property endsParagraph true if a paragraph ends with this sentence, so a pause follows it.
 */
data class Sentence(
    val start: Int,
    val end: Int,
    val text: String,
    val endsParagraph: Boolean,
)
