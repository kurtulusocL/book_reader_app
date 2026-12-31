package com.kurtulusocl.bookreader.search

import android.content.res.Resources
import com.kurtulusocl.bookreader.R

/**
 * Makes texts comparable in a search. Letter case is ignored, and a letter that a keyboard without it cannot type
 * counts as its plain form ("ş" as "s"), so "Ayse" finds "Ayşe". Every character becomes exactly one character, so a
 * position in the folded text is the same position in the original text.
 *
 * @param plainForms one item per letter: the letter followed by its plain form ("şs" folds "ş" and "Ş" to "s").
 */
class LetterFolding(plainForms: Collection<String>) {

    private val plainFormOf: Map<Char, Char> = buildMap {
        for (item in plainForms) {
            require(item.length == ITEM_LENGTH) { "A folding item is a letter and its plain form: $item" }
            put(item[0].lowercaseChar(), item[1])
        }
    }

    /** [text] in lower case with every letter of the table replaced by its plain form; as long as [text]. */
    fun fold(text: String): String = buildString(text.length) {
        for (char in text) append(foldChar(char))
    }

    private fun foldChar(char: Char): Char {
        val lower = char.lowercaseChar()
        return plainFormOf[lower] ?: lower
    }

    companion object {
        private const val ITEM_LENGTH = 2

        /** The letters listed in `search_letter_folds` of `config.xml`. */
        fun load(resources: Resources): LetterFolding =
            LetterFolding(resources.getStringArray(R.array.search_letter_folds).asList())
    }
}
