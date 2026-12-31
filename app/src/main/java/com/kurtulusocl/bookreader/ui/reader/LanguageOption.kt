package com.kurtulusocl.bookreader.ui.reader

import android.content.res.Resources
import com.kurtulusocl.bookreader.R
import java.util.Locale

/** A language the user can pick for a book. */
data class LanguageOption(
    val tag: String,
    val label: String,
)

/** The name of a language in the language of the phone, for example "Türkçe". */
fun languageLabel(languageTag: String): String {
    val displayLocale = Locale.getDefault()
    return Locale.forLanguageTag(languageTag)
        .getDisplayLanguage(displayLocale)
        .replaceFirstChar { it.titlecase(displayLocale) }
}

/** The languages listed in `language_detection.xml`. */
fun languageOptions(resources: Resources): List<LanguageOption> =
    resources.getStringArray(R.array.language_tags).map { LanguageOption(tag = it, label = languageLabel(it)) }
