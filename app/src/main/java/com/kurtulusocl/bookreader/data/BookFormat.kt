package com.kurtulusocl.bookreader.data

/** The kinds of book files the app can read. */
enum class BookFormat(val extension: String, val mimeType: String) {
    PDF(".pdf", "application/pdf"),
    EPUB(".epub", "application/epub+zip"),
    TXT(".txt", "text/plain"),
    DOCX(".docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    ;

    companion object {

        /**
         * Types offered by the file picker. Some phones do not know the type of an EPUB file and call it
         * a generic binary file, so that one is offered too; files of other kinds are refused when added.
         */
        val PICKER_MIME_TYPES: Array<String> =
            entries.map { it.mimeType }.toTypedArray() + "application/octet-stream"

        /** The format stored in the database; PDF for a value that is missing or unknown. */
        fun fromStored(value: String?): BookFormat = entries.firstOrNull { it.name == value } ?: PDF

        fun fromFileName(fileName: String?): BookFormat? =
            if (fileName == null) null else entries.firstOrNull { fileName.endsWith(it.extension, ignoreCase = true) }

        fun fromMimeType(mimeType: String?): BookFormat? =
            if (mimeType == null) null else entries.firstOrNull { it.mimeType.equals(mimeType, ignoreCase = true) }
    }
}
