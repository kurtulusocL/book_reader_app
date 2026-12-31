package com.kurtulusocl.bookreader.ui.library

import com.kurtulusocl.bookreader.data.Book
import com.kurtulusocl.bookreader.search.LetterFolding
import com.kurtulusocl.bookreader.settings.LibraryFilter
import com.kurtulusocl.bookreader.settings.LibrarySort
import com.kurtulusocl.bookreader.settings.LibraryView
import java.text.Collator
import java.util.Locale

/**
 * The books that match [query] (a part of the name or of the author; letter case and the differences [folding] removes
 * are ignored, so "ayse" finds "Ayşe") and the filter of [view], in the order of [view].
 */
fun List<Book>.arranged(view: LibraryView, query: String, locale: Locale, folding: LetterFolding): List<Book> {
    val needle = folding.fold(query.trim())
    val matching = filter { book ->
        (needle.isEmpty() || folding.fold(book.displayName).contains(needle) ||
            book.author?.let(folding::fold)?.contains(needle) == true) &&
            when (view.filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.READING -> !book.finished
                LibraryFilter.FINISHED -> book.finished
            }
    }
    val collator = Collator.getInstance(locale)
    val byName = Comparator<Book> { first, second -> collator.compare(first.displayName, second.displayName) }
    val ascending: Comparator<Book> = when (view.sort) {
        LibrarySort.LAST_OPENED -> compareBy { it.lastOpenedAt }
        LibrarySort.ADDED -> compareBy { it.addedAt }
        LibrarySort.NAME -> byName
        LibrarySort.AUTHOR -> Comparator<Book> { first, second ->
            collator.compare(first.author.orEmpty(), second.author.orEmpty())
        }.then(byName)
    }
    if (view.sort != LibrarySort.AUTHOR) return matching.sortedWith(if (view.descending) ascending.reversed() else ascending)
    // Books that name no author stay at the end, whichever way the authors are ordered.
    val (named, unnamed) = matching.partition { !it.author.isNullOrBlank() }
    return named.sortedWith(if (view.descending) ascending.reversed() else ascending) + unnamed.sortedWith(byName)
}
