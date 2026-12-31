package com.kurtulusocl.bookreader.language

/** A language and its most common words (all lower case). */
class LanguageProfile(
    val tag: String,
    val stopWords: Set<String>,
)
