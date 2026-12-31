package com.kurtulusocl.bookreader.plaintext

import com.kurtulusocl.bookreader.text.BookOpenException
import com.kurtulusocl.bookreader.text.BookSession
import com.kurtulusocl.bookreader.text.BookTextSource
import com.kurtulusocl.bookreader.text.InMemoryBookSession
import com.kurtulusocl.bookreader.text.TextPaginator
import com.kurtulusocl.bookreader.text.TextSkipOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.charset.Charset

/**
 * [BookTextSource] for plain text files; the whole text is read when the book is opened.
 *
 * @param fallbackCharset encoding used for a file that is not valid UTF-8 (for example "windows-1254").
 * @param maxBytes files larger than this are refused, so a huge file cannot fill the memory.
 * @param wrappedBlankLinePercent see [PlainTextParser].
 */
class PlainTextSource(
    private val paginator: TextPaginator,
    fallbackCharset: String,
    private val maxBytes: Long,
    wrappedBlankLinePercent: Int,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BookTextSource {

    private val decoder = TextDecoder(Charset.forName(fallbackCharset))
    private val parser = PlainTextParser(wrappedBlankLinePercent)

    override suspend fun open(file: File, options: TextSkipOptions): BookSession = withContext(ioDispatcher) {
        try {
            if (file.length() > maxBytes) throw BookOpenException("The text file is too large: ${file.name}")
            val text = decoder.decode(file.readBytes())
            val pages = paginator.paginate(parser.paragraphs(text))
            InMemoryBookSession(pages, emptyList())
        } catch (error: CancellationException) {
            throw error
        } catch (error: BookOpenException) {
            throw error
        } catch (error: IOException) {
            throw BookOpenException("Cannot read the text file: ${file.name}", error)
        }
    }
}
