package com.kurtulusocl.bookreader.docx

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

/** [BookTextSource] for Word (.docx) documents; the whole text is read when the book is opened. */
class DocxTextSource(
    paginator: TextPaginator,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BookTextSource {

    private val parser = DocxParser(paginator)

    override suspend fun open(file: File, options: TextSkipOptions): BookSession = withContext(ioDispatcher) {
        try {
            val result = parser.parse(file)
            InMemoryBookSession(result.pages, result.chapters, result.author)
        } catch (error: CancellationException) {
            throw error
        } catch (error: BookOpenException) {
            throw error
        } catch (error: Exception) {
            throw BookOpenException("Cannot read the Word document: ${file.name}", error)
        }
    }
}
