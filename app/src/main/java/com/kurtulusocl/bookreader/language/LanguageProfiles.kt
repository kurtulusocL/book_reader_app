package com.kurtulusocl.bookreader.language

import android.content.res.Resources
import com.kurtulusocl.bookreader.R

/** Reads the supported languages and their common words from `language_detection.xml`. */
object LanguageProfiles {

    fun load(resources: Resources): List<LanguageProfile> {
        val tags = resources.getStringArray(R.array.language_tags)
        val wordLists = resources.obtainTypedArray(R.array.language_stop_words)
        try {
            return tags.mapIndexed { index, tag ->
                val listId = wordLists.getResourceId(index, 0)
                LanguageProfile(tag = tag, stopWords = resources.getStringArray(listId).toHashSet())
            }
        } finally {
            wordLists.recycle()
        }
    }
}
