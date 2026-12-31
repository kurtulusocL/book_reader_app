package com.kurtulusocl.bookreader.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Keeps the names of the books of one kind apart. A book whose name is already taken gets the date it was added
 * behind its name ("Book_2026-10-18"), and a counter if even that is taken ("Book_2026-10-18_2"). Because of this a
 * name tells one book from another, which is what a restored backup is matched by.
 *
 * @param separator written before the date and before the counter.
 * @param datePattern pattern of the date (see [DateTimeFormatter]); it may only use numeric fields such as "yyyy-MM-dd".
 * @param clock the current time in milliseconds.
 */
class DuplicateNames(
    private val separator: String,
    datePattern: String,
    private val clock: () -> Long,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {

    private val formatter = DateTimeFormatter.ofPattern(datePattern)

    /** The date and counter this class adds to a name, as a pattern, at the end of a name. */
    private val suffix = Regex(
        Regex.escape(separator) + datePattern.map(::patternOf).joinToString("") +
            "(?:" + Regex.escape(separator) + "\\d+)?$",
    )

    /** Today's date written the way it is written in names. */
    fun today(): String = Instant.ofEpochMilli(clock()).atZone(zone()).format(formatter)

    /**
     * [name] when no name in [takenNames] is the same (letter case ignored); otherwise [name] with the date, and with
     * a counter if that is taken as well.
     */
    fun unique(name: String, takenNames: Collection<String>): String {
        val taken = takenNames.mapTo(HashSet()) { it.lowercase() }
        if (name.lowercase() !in taken) return name
        val dated = name + separator + today()
        if (dated.lowercase() !in taken) return dated
        var counter = FIRST_COUNTER
        while ((dated + separator + counter).lowercase() in taken) counter++
        return dated + separator + counter
    }

    /** [name] without the date and counter this class may have added; [name] itself if it has none. */
    fun baseName(name: String): String {
        val base = name.replace(suffix, "")
        return base.ifEmpty { name }
    }

    /** Whether the two names are the same once the date and counter are taken off, letter case ignored. */
    fun sameBase(first: String, second: String): Boolean = baseName(first).equals(baseName(second), ignoreCase = true)

    private fun patternOf(char: Char): String = if (char.isLetter()) "\\d" else Regex.escape(char.toString())

    private companion object {
        const val FIRST_COUNTER = 2
    }
}
