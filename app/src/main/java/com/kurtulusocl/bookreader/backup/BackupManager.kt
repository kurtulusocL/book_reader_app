package com.kurtulusocl.bookreader.backup

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Writes the reading positions, bookmarks, finished marks and settings into one file and puts them back from it. The
 * place of the file is chosen by the user with the system's file picker, so any place that picker offers works
 * (the phone, an SD card, Google Drive...) and the app needs no storage permission and no sign-in.
 *
 * Restoring and creating a backup must be called on the main thread, because settings are changed there.
 *
 * @param maxBytes a file larger than this is not a backup of this app, and is not read.
 * @param fileNameFormat the suggested name of a new backup file, with the date in its first argument.
 * @param dateStamp today's date as it is written in file names.
 */
class BackupManager(
    context: Context,
    private val library: LibraryBackup,
    private val settings: SettingsBackup,
    private val codec: BackupCodec,
    private val maxBytes: Int,
    private val fileNameFormat: String,
    private val dateStamp: () -> String,
    private val clock: () -> Long = System::currentTimeMillis,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    private val contentResolver = context.applicationContext.contentResolver

    /** The name suggested for a new backup file. */
    fun suggestedFileName(): String = String.format(Locale.ROOT, fileNameFormat, dateStamp())

    /**
     * Writes a backup into the file behind [uri].
     *
     * @throws BackupException when the file cannot be written.
     */
    suspend fun export(uri: Uri): BackupSummary {
        val books = library.snapshot()
        val text = codec.encode(BackupContent(clock(), books, settings.read()))
        withContext(ioDispatcher) {
            try {
                val output = contentResolver.openOutputStream(uri, WRITE_MODE)
                    ?: throw BackupException(BackupException.Reason.WRITE_FAILED)
                output.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            } catch (error: IOException) {
                throw BackupException(BackupException.Reason.WRITE_FAILED, error)
            } catch (error: SecurityException) {
                throw BackupException(BackupException.Reason.WRITE_FAILED, error)
            }
        }
        return BackupSummary(books = books.size, bookmarks = books.sumOf { it.bookmarks.size })
    }

    /**
     * Puts back what the backup in the file behind [uri] holds.
     *
     * @throws BackupException when the file cannot be read or is not a backup this app can use.
     */
    suspend fun restore(uri: Uri): RestoreSummary {
        val content = codec.decode(readText(uri))
        val result = library.restore(content.books)
        content.settings?.let(settings::restore)
        return RestoreSummary(matched = result.matched, waiting = result.waiting)
    }

    private suspend fun readText(uri: Uri): String = withContext(ioDispatcher) {
        try {
            val input = contentResolver.openInputStream(uri)
                ?: throw BackupException(BackupException.Reason.READ_FAILED)
            input.use { stream ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(BUFFER_BYTES)
                var total = 0
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) throw BackupException(BackupException.Reason.NOT_A_BACKUP)
                    output.write(buffer, 0, read)
                }
                String(output.toByteArray(), Charsets.UTF_8)
            }
        } catch (error: IOException) {
            throw BackupException(BackupException.Reason.READ_FAILED, error)
        } catch (error: SecurityException) {
            throw BackupException(BackupException.Reason.READ_FAILED, error)
        }
    }

    private companion object {
        /** "Write and truncate": an older, longer file at the same place is replaced, not overwritten in part. */
        const val WRITE_MODE = "wt"
        const val BUFFER_BYTES = 8192
    }
}
