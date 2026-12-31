package com.kurtulusocl.bookreader.data

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.kurtulusocl.bookreader.R
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Copies a book (PDF, EPUB, Word or text file) picked by the user into the app's private storage so the book
 * stays available even if the original file is moved or deleted. No storage permission is needed.
 */
class BookImporter(
    context: Context,
    private val storage: BookStorage,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    private val appContext = context.applicationContext
    private val headerScanBytes = appContext.resources.getInteger(R.integer.book_header_scan_bytes)
    private val sharedTitleChars = appContext.resources.getInteger(R.integer.shared_text_title_chars)

    /**
     * Copies the file behind [uri] into the library.
     *
     * @throws BookImportException when the file cannot be copied or is not a supported book.
     */
    suspend fun import(uri: Uri): ImportedBook = withContext(ioDispatcher) {
        val fileName = resolveFileName(uri)
        val format = formatOf(uri, fileName)
            ?: throw BookImportException(BookImportException.Reason.UNSUPPORTED_FILE)
        val id = storage.newId()
        val target = storage.fileFor(id, format)
        var succeeded = false
        try {
            storage.prepare()
            copyContent(uri, target)
            verifySignature(target, format)
            succeeded = true
        } finally {
            if (!succeeded) target.delete()
        }
        ImportedBook(id = id, format = format, file = target, displayName = displayNameOf(fileName, format) ?: appContext.getString(R.string.book_untitled))
    }

    /**
     * Keeps a text that another app shared as a text book. The name is [title] when there is one, otherwise the
     * beginning of the text.
     *
     * @throws BookImportException when the text cannot be written.
     */
    suspend fun importText(text: String, title: String?): ImportedBook = withContext(ioDispatcher) {
        val id = storage.newId()
        val target = storage.fileFor(id, BookFormat.TXT)
        try {
            storage.prepare()
            target.writeText(text, Charsets.UTF_8)
        } catch (error: IOException) {
            target.delete()
            throw BookImportException(BookImportException.Reason.COPY_FAILED, error)
        }
        ImportedBook(id = id, format = BookFormat.TXT, file = target, displayName = sharedTextTitle(text, title))
    }

    private fun sharedTextTitle(text: String, title: String?): String {
        val given = title?.trim().orEmpty()
        val source = given.ifEmpty { text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty() }
        if (source.isEmpty()) return appContext.getString(R.string.shared_text_title)
        return if (source.length > sharedTitleChars) source.take(sharedTitleChars).trimEnd() + ELLIPSIS else source
    }

    /**
     * The name and kind the file behind [uri] would get in the library, without copying it. Null when it is not a
     * supported book, when it has no name, or when it cannot be read.
     */
    suspend fun identify(uri: Uri): BookIdentity? = withContext(ioDispatcher) {
        try {
            val fileName = resolveFileName(uri)
            val format = formatOf(uri, fileName) ?: return@withContext null
            val displayName = displayNameOf(fileName, format) ?: return@withContext null
            BookIdentity(displayName = displayName, format = format)
        } catch (error: SecurityException) {
            null
        }
    }

    /** The size in bytes of the file behind [uri]; null when it cannot be told. */
    suspend fun sizeOf(uri: Uri): Long? = withContext(ioDispatcher) {
        val reported = queryRow(uri) { cursor -> cursor.longOf(OpenableColumns.SIZE) }
        val size = reported ?: if (uri.scheme == ContentResolver.SCHEME_FILE) uri.path?.let { File(it).length() } else null
        size?.takeIf { it >= 0 }
    }

    private fun formatOf(uri: Uri, fileName: String?): BookFormat? =
        BookFormat.fromFileName(fileName)
            ?: BookFormat.fromMimeType(appContext.contentResolver.getType(uri))

    private fun copyContent(uri: Uri, target: File) {
        try {
            val input = appContext.contentResolver.openInputStream(uri)
                ?: throw BookImportException(BookImportException.Reason.COPY_FAILED)
            input.use { source -> target.outputStream().use { sink -> source.copyTo(sink) } }
        } catch (error: IOException) {
            throw BookImportException(BookImportException.Reason.COPY_FAILED, error)
        } catch (error: SecurityException) {
            throw BookImportException(BookImportException.Reason.COPY_FAILED, error)
        }
    }

    /**
     * A PDF starts with "%PDF-" (the specification allows a little junk before it, so a short prefix is
     * scanned), an EPUB and a Word document are ZIP files, and a text file has no zero bytes (unless it is UTF-16, which starts
     * with a byte order mark).
     */
    private fun verifySignature(file: File, format: BookFormat) {
        val buffer = ByteArray(headerScanBytes)
        val bytesRead = try {
            file.inputStream().use { it.read(buffer) }
        } catch (error: IOException) {
            throw BookImportException(BookImportException.Reason.COPY_FAILED, error)
        }
        if (bytesRead <= 0) throw BookImportException(BookImportException.Reason.UNSUPPORTED_FILE)
        val valid = when (format) {
            BookFormat.PDF -> String(buffer, 0, bytesRead, Charsets.ISO_8859_1).contains(PDF_SIGNATURE)
            BookFormat.EPUB, BookFormat.DOCX -> bytesRead >= ZIP_SIGNATURE.size &&
                ZIP_SIGNATURE.indices.all { buffer[it] == ZIP_SIGNATURE[it] }
            BookFormat.TXT -> startsWith(buffer, bytesRead, UTF16_LE_BOM) || startsWith(buffer, bytesRead, UTF16_BE_BOM) ||
                (0 until bytesRead).none { buffer[it] == ZERO_BYTE }
        }
        if (!valid) throw BookImportException(BookImportException.Reason.UNSUPPORTED_FILE)
    }

    private fun startsWith(buffer: ByteArray, length: Int, prefix: ByteArray): Boolean =
        length >= prefix.size && prefix.indices.all { buffer[it] == prefix[it] }

    private fun resolveFileName(uri: Uri): String? {
        val name = queryDisplayName(uri) ?: nameFromLink(uri) ?: nameFromQuery(uri)
        if (name == null) Log.w(TAG, "No file name found for $uri (type ${appContext.contentResolver.getType(uri)}, columns ${columnsOf(uri)})")
        return name
    }

    private fun queryDisplayName(uri: Uri): String? =
        queryRow(uri) { cursor ->
            NAME_COLUMNS.firstNotNullOfOrNull { column -> cursor.stringOf(column)?.takeIf { it.isNotBlank() } }
        }

    /**
     * Providers that do not answer a request for the name column alone often still list the file in another column,
     * as a title or as a path. A value is accepted only when it ends like a book file.
     */
    private fun nameFromQuery(uri: Uri): String? =
        queryRow(uri) { cursor ->
            PATH_COLUMNS.firstNotNullOfOrNull { column -> cursor.stringOf(column)?.let(::lastNameOf)?.takeIf { BookFormat.fromFileName(it) != null } }
        }

    private fun columnsOf(uri: Uri): List<String> = queryRow(uri) { it.columnNames.toList() } ?: emptyList()

    private fun <T> queryRow(uri: Uri, read: (Cursor) -> T?): T? =
        try {
            appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor -> if (cursor.moveToFirst()) read(cursor) else null }
        } catch (error: RuntimeException) {
            null
        }

    private fun Cursor.stringOf(column: String): String? {
        val index = getColumnIndex(column)
        return if (index >= 0) runCatching { getString(index) }.getOrNull() else null
    }

    private fun Cursor.longOf(column: String): Long? {
        val index = getColumnIndex(column)
        return if (index >= 0 && !isNull(index)) runCatching { getLong(index) }.getOrNull() else null
    }

    private fun lastNameOf(value: String): String = Uri.decode(value).substringAfterLast('/').substringAfterLast(':')

    /**
     * Some file managers hand over a link whose provider cannot tell the file name. The name is then taken from the
     * end of the link, but only when it carries a book extension, so a bare number is never used as a title.
     */
    private fun nameFromLink(uri: Uri): String? =
        listOfNotNull(uri.lastPathSegment, uri.path, uri.getQueryParameter("name"), uri.getQueryParameter("filename"))
            .map(::lastNameOf)
            .firstOrNull { BookFormat.fromFileName(it) != null }

    private fun displayNameOf(fileName: String?, format: BookFormat): String? {
        val name = fileName ?: return null
        return if (name.endsWith(format.extension, ignoreCase = true)) name.dropLast(format.extension.length) else name
    }

    private companion object {
        const val TAG = "BookImporter"
        val NAME_COLUMNS = listOf(OpenableColumns.DISPLAY_NAME, "_display_name", "title", "name")
        val PATH_COLUMNS = listOf("_data", "document_id", "relative_path")
        const val ELLIPSIS = "…"
        const val PDF_SIGNATURE = "%PDF-"
        const val ZERO_BYTE: Byte = 0

        /** "PK", the start of every ZIP file. */
        val ZIP_SIGNATURE = byteArrayOf(0x50, 0x4B)
        val UTF16_LE_BOM = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
        val UTF16_BE_BOM = byteArrayOf(0xFE.toByte(), 0xFF.toByte())
    }
}
