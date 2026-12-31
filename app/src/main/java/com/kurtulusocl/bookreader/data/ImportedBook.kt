package com.kurtulusocl.bookreader.data

import java.io.File

/**
 * A book file that has been copied into the app's private storage.
 *
 * @property id unique identifier, also used as the stored file name.
 * @property file the private copy of the file.
 * @property displayName the original file name without its extension.
 */
data class ImportedBook(
    val id: String,
    val format: BookFormat,
    val file: File,
    val displayName: String,
)
