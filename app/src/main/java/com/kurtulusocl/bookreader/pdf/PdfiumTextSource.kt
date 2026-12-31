package com.kurtulusocl.bookreader.pdf

import android.content.Context
import android.os.ParcelFileDescriptor
import com.kurtulusocl.bookreader.R
import com.kurtulusocl.bookreader.text.BookOpenException
import com.kurtulusocl.bookreader.text.BookSession
import com.kurtulusocl.bookreader.text.BookTextSource
import com.kurtulusocl.bookreader.text.TextSkipOptions
import io.legere.pdfiumandroid.PdfDocument
import io.legere.pdfiumandroid.PdfiumCore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** [BookTextSource] implemented with the Pdfium library. */
class PdfiumTextSource(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BookTextSource {

    private val appContext = context.applicationContext
    private val minTextChars = appContext.resources.getInteger(R.integer.pdf_min_text_chars)
    private val cleaner = PageTextCleaner(
        shortLinePercent = appContext.resources.getInteger(R.integer.pdf_paragraph_short_line_percent),
    )
    private val headerFooterRemover = RepeatedEdgeLineRemover(
        edgeLines = appContext.resources.getInteger(R.integer.pdf_furniture_edge_lines),
        neighbourRadius = appContext.resources.getInteger(R.integer.pdf_furniture_neighbour_radius),
        minRepeats = appContext.resources.getInteger(R.integer.pdf_furniture_min_repeats),
        maxLineChars = appContext.resources.getInteger(R.integer.pdf_furniture_max_line_chars),
    )
    private val footnoteRemover = FootnoteRemover(
        maxPagePercent = appContext.resources.getInteger(R.integer.pdf_footnote_max_page_percent),
    )
    private val core by lazy { PdfiumCore(appContext) }

    override suspend fun open(file: File, options: TextSkipOptions): BookSession = withContext(ioDispatcher) {
        val document = openDocument(file)
        try {
            PdfiumSession(
                document = document,
                cleaner = cleaner,
                headerFooterRemover = headerFooterRemover.takeIf { options.skipHeadersFooters },
                footnoteRemover = footnoteRemover.takeIf { options.skipFootnotes },
                minTextChars = minTextChars,
                ioDispatcher = ioDispatcher,
            )
        } catch (error: Exception) {
            document.close()
            if (error is CancellationException) throw error
            throw BookOpenException("Cannot read the PDF: ${file.name}", error)
        }
    }

    /** The document owns [ParcelFileDescriptor] and closes it with itself; it is only closed here on failure. */
    private fun openDocument(file: File): PdfDocument {
        val descriptor = try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        } catch (error: IOException) {
            throw BookOpenException("Cannot open the PDF file: ${file.name}", error)
        }
        return try {
            core.newDocument(descriptor)
        } catch (error: Exception) {
            descriptor.close()
            if (error is CancellationException) throw error
            throw BookOpenException("Cannot open the PDF: ${file.name}", error)
        }
    }
}
