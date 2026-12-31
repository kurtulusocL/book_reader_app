package com.kurtulusocl.bookreader.data

import android.content.Context
import android.graphics.Bitmap
import com.kurtulusocl.bookreader.R
import java.io.File
import java.io.IOException
import java.util.UUID

/** Knows where the book files of the library are kept in the app's private storage. */
class BookStorage(context: Context) {

    private val directory = context.applicationContext.let { appContext ->
        File(appContext.filesDir, appContext.getString(R.string.books_directory))
    }

    private val coversDirectory = context.applicationContext.let { appContext ->
        File(appContext.filesDir, appContext.getString(R.string.covers_directory))
    }
    private val coverQuality = context.applicationContext.resources.getInteger(R.integer.cover_jpeg_quality)

    /** The longer edge, in pixels, of the covers that are kept. */
    val coverMaxEdgePx: Int = context.applicationContext.resources.getInteger(R.integer.cover_max_edge_px)

    fun newId(): String = UUID.randomUUID().toString()

    fun fileFor(id: String, format: BookFormat): File = File(directory, "$id${format.extension}")

    /** The cover picture of the book; the file exists only if a cover was saved. */
    fun coverFileFor(id: String): File = File(coversDirectory, "$id.jpg")

    /** Keeps [bitmap] as the cover of the book; false if it could not be written. */
    fun saveCover(id: String, bitmap: Bitmap): Boolean {
        val file = coverFileFor(id)
        return try {
            coversDirectory.mkdirs()
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, coverQuality, it) }
                .also { written -> if (!written) file.delete() }
        } catch (error: IOException) {
            file.delete()
            false
        }
    }

    /** Creates the folder if it does not exist yet. */
    fun prepare() {
        directory.mkdirs()
    }

    /** Deletes the file and the cover of the book, whatever its format is. */
    fun delete(id: String) {
        BookFormat.entries.forEach { fileFor(id, it).delete() }
        coverFileFor(id).delete()
    }
}
