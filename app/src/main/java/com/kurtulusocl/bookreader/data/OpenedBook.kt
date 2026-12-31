package com.kurtulusocl.bookreader.data

import com.kurtulusocl.bookreader.text.BookSession

/** A book ready to be read. The caller must close [session] when done. */
class OpenedBook(
    val book: Book,
    val session: BookSession,
)
