package com.kurtulusocl.bookreader.settings

/** What the library list is ordered by. */
enum class LibrarySort { LAST_OPENED, ADDED, NAME, AUTHOR }

/** Which books the library list shows. */
enum class LibraryFilter { ALL, READING, FINISHED }

/** How the user wants the library list: its order and which books it shows. */
data class LibraryView(
    val sort: LibrarySort = LibrarySort.LAST_OPENED,
    val descending: Boolean = true,
    val filter: LibraryFilter = LibraryFilter.ALL,
)
