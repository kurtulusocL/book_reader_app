package com.kurtulusocl.bookreader.language

/** Guesses the language of a text. */
interface LanguageDetector {

    /** The language tag (for example "tr"), or null when the text is too short or not recognised. */
    fun detect(text: String): String?
}
