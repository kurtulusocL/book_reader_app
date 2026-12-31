package com.kurtulusocl.bookreader.backup

import com.kurtulusocl.bookreader.data.BookIdentity
import com.kurtulusocl.bookreader.data.DuplicateNames

/** A book of the library that backup entries are looked for. */
data class BookTarget(val id: String, val identity: BookIdentity)

/** The result of [BackupMatcher.match]: which entry belongs to which book, and the entries no book was found for. */
data class Matching(val matches: List<Pair<String, BackupBook>>, val unmatched: List<BackupBook>)

/**
 * Finds the book of the library that each entry of a backup belongs to. Books are matched by kind and name, letter
 * case ignored. Names are looked at twice: first as they are, then without the date that was added to a repeated name
 * ("Book_2026-10-18" is "Book"), because the same book added on another day carries another date. An entry belongs to
 * at most one book and a book gets at most one entry.
 */
class BackupMatcher(private val names: DuplicateNames) {

    fun match(targets: List<BookTarget>, entries: List<BackupBook>): Matching {
        val remaining = entries.toMutableList()
        val matches = ArrayList<Pair<String, BackupBook>>()
        val unmatchedTargets = ArrayList<BookTarget>()
        for (target in targets) {
            val index = remaining.indexOfFirst { entry ->
                entry.identity.format == target.identity.format &&
                    entry.identity.displayName.equals(target.identity.displayName, ignoreCase = true)
            }
            if (index >= 0) matches += target.id to remaining.removeAt(index) else unmatchedTargets += target
        }
        for (target in unmatchedTargets) {
            val index = remaining.indexOfFirst { entry ->
                entry.identity.format == target.identity.format &&
                    names.sameBase(entry.identity.displayName, target.identity.displayName)
            }
            if (index >= 0) matches += target.id to remaining.removeAt(index)
        }
        return Matching(matches, remaining)
    }
}
