package com.kurtulusocl.bookreader.data

/** Thrown when a picked file cannot be added to the library. */
class BookImportException(
    val reason: Reason,
    cause: Throwable? = null,
) : Exception(reason.name, cause) {

    enum class Reason {
        /** The file is not a PDF, an EPUB or a text file, or it does not look like one. */
        UNSUPPORTED_FILE,

        /** The file could not be read or written. */
        COPY_FAILED,
    }
}
