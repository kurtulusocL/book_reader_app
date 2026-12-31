package com.kurtulusocl.bookreader.text

/**
 * What the reader leaves out of the text it reads aloud.
 *
 * Web addresses are removed from every kind of book after the text has been read, so changing [skipUrls] never
 * needs the text cache to be rebuilt. Headers, footers and footnotes are taken out of a PDF while its pages are
 * extracted, so the cache of a PDF depends on them; see [cacheVersion].
 */
data class TextSkipOptions(
    val skipUrls: Boolean,
    val skipHeadersFooters: Boolean,
    val skipFootnotes: Boolean,
) {

    /** The stamp under which the extracted text of a PDF is cached with these options. */
    fun cacheVersion(baseVersion: Int): Int {
        var flags = 0
        if (skipHeadersFooters) flags = flags or HEADERS_FOOTERS_FLAG
        if (skipFootnotes) flags = flags or FOOTNOTES_FLAG
        return baseVersion * VARIANTS + flags
    }

    companion object {
        private const val HEADERS_FOOTERS_FLAG = 1
        private const val FOOTNOTES_FLAG = 2

        /** Number of different ways a PDF page can be extracted: headers and footnotes each on or off. */
        private const val VARIANTS = 4

        val NONE = TextSkipOptions(skipUrls = false, skipHeadersFooters = false, skipFootnotes = false)
    }
}
