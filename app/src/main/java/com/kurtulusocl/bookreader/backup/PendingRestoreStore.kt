package com.kurtulusocl.bookreader.backup

import android.util.Log
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Keeps the entries of a restored backup whose books were not in the library, in a file in the app's private storage,
 * until those books are added.
 */
class PendingRestoreStore(
    private val file: File,
    private val codec: BackupCodec,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    suspend fun read(): List<BackupBook> = withContext(ioDispatcher) {
        try {
            if (file.exists()) codec.decode(file.readText(Charsets.UTF_8)).books else emptyList()
        } catch (error: IOException) {
            emptyList()
        } catch (error: BackupException) {
            emptyList()
        }
    }

    /** Replaces what is kept; an empty list removes the file. */
    suspend fun write(books: List<BackupBook>) {
        withContext(ioDispatcher) { writeNow(books) }
    }

    private fun writeNow(books: List<BackupBook>) {
        try {
            if (books.isEmpty()) {
                file.delete()
                return
            }
            // Written aside and renamed, so a failure halfway never leaves a half written file.
            val temp = File(file.parentFile, file.name + TEMP_SUFFIX)
            temp.writeText(codec.encode(BackupContent(0L, books, null)), Charsets.UTF_8)
            if (!temp.renameTo(file)) throw IOException("Cannot replace ${file.name}")
        } catch (error: IOException) {
            // The kept state is a convenience; the restore itself is already done.
            Log.w(TAG, "Could not keep the entries that wait for their books", error)
        }
    }

    private companion object {
        const val TAG = "PendingRestoreStore"
        const val TEMP_SUFFIX = ".tmp"
    }
}
