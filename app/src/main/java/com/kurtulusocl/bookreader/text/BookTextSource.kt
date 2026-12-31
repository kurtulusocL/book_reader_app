package com.kurtulusocl.bookreader.text

import java.io.File

/** Opens the file of one kind of book for text extraction. The library behind it can be replaced without touching callers. */
interface BookTextSource {

    /**
     * Opens [file] and returns a session for reading its text. [options] says what to leave out while the text
     * is extracted; a source that has nothing to leave out ignores it.
     *
     * @throws BookOpenException when the file cannot be opened.
     */
    suspend fun open(file: File, options: TextSkipOptions): BookSession
}
