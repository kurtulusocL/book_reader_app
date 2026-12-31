package com.kurtulusocl.bookreader.text

/** Thrown when a book file cannot be opened (missing, damaged, password protected, unsupported or empty). */
class BookOpenException(message: String, cause: Throwable? = null) : Exception(message, cause)
