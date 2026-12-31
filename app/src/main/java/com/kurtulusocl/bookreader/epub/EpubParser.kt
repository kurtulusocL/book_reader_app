package com.kurtulusocl.bookreader.epub

import android.net.Uri
import android.util.Xml
import com.kurtulusocl.bookreader.text.BookOpenException
import com.kurtulusocl.bookreader.text.Chapter
import com.kurtulusocl.bookreader.text.TextPaginator
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Reads an EPUB with the platform's own ZIP and XML parsers: the package file lists the chapters in
 * reading order, the text of each is extracted and cut into pages, and the table of contents (EPUB 3
 * navigation document or EPUB 2 NCX file) is mapped to those pages.
 */
internal class EpubParser(
    private val htmlText: HtmlTextExtractor,
    private val paginator: TextPaginator,
    private val maxCoverBytes: Int,
) {

    class Result(
        val pages: List<String>,
        val chapters: List<Chapter>,
        val author: String?,
        val coverBytes: ByteArray?,
    )

    private class ManifestItem(val id: String, val href: String, val mediaType: String, val properties: String)

    private class PackageFile(
        val manifest: Map<String, ManifestItem>,
        val spine: List<ManifestItem>,
        val ncxId: String?,
        val author: String?,
        val coverId: String?,
    )

    fun parse(file: File): Result = ZipFile(file).use { zip ->
        val packagePath = findPackagePath(zip)
        val packageDirectory = packagePath.substringBeforeLast('/', "")
        val book = readPackage(zip, packagePath)

        val pages = ArrayList<String>()
        val firstPageOf = HashMap<String, Int>()
        for (item in book.spine) {
            if (!isHtml(item)) continue
            val path = resolve(packageDirectory, item.href)
            val bytes = zip.readEntry(path) ?: continue
            firstPageOf[path] = pages.size
            pages += paginator.paginate(htmlText.paragraphs(bytes.toString(Charsets.UTF_8)))
        }

        val chapters = try {
            readChapters(zip, book, packageDirectory, firstPageOf, pages.size)
        } catch (error: Exception) {
            // A broken table of contents only means there is no list of chapters.
            emptyList()
        }
        val coverBytes = try {
            readCover(zip, book, packageDirectory)
        } catch (error: Exception) {
            // A cover that cannot be read only means the book has no cover picture.
            null
        }
        Result(pages, chapters, book.author, coverBytes)
    }

    /** The cover image named by the package file (EPUB 2 "cover" entry or EPUB 3 "cover-image" property). */
    private fun readCover(zip: ZipFile, book: PackageFile, packageDirectory: String): ByteArray? {
        val candidates = listOfNotNull(book.coverId?.let { book.manifest[it] }) +
            book.manifest.values.filter { COVER_IMAGE_PROPERTY in it.properties.split(' ') }
        val item = candidates.firstOrNull { it.mediaType.startsWith(IMAGE_MEDIA_PREFIX) } ?: return null
        val entry = zip.entryFor(resolve(packageDirectory, item.href)) ?: return null
        if (entry.size > maxCoverBytes) return null
        return zip.getInputStream(entry).use { it.readBytes() }
    }

    private fun isHtml(item: ManifestItem): Boolean =
        item.mediaType == XHTML_MEDIA_TYPE || item.mediaType == HTML_MEDIA_TYPE ||
            item.href.substringBefore('#').let { it.endsWith(".xhtml", true) || it.endsWith(".html", true) || it.endsWith(".htm", true) }

    private fun findPackagePath(zip: ZipFile): String {
        val bytes = zip.readEntry(CONTAINER_PATH) ?: throw BookOpenException("This EPUB has no container file")
        val parser = newParser(bytes)
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && localName(parser.name) == "rootfile") {
                parser.getAttributeValue(null, "full-path")?.let { return it }
            }
            event = parser.next()
        }
        throw BookOpenException("This EPUB does not say where its content is")
    }

    private fun readPackage(zip: ZipFile, path: String): PackageFile {
        val bytes = zip.readEntry(path) ?: throw BookOpenException("This EPUB has no package file")
        val manifest = LinkedHashMap<String, ManifestItem>()
        val spineIds = ArrayList<String>()
        var ncxId: String? = null
        var coverId: String? = null
        val authors = ArrayList<String>()
        val parser = newParser(bytes)
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (localName(parser.name)) {
                    "item" -> {
                        val id = parser.getAttributeValue(null, "id")
                        val href = parser.getAttributeValue(null, "href")
                        if (id != null && href != null) {
                            manifest[id] = ManifestItem(
                                id = id,
                                href = href,
                                mediaType = parser.getAttributeValue(null, "media-type").orEmpty(),
                                properties = parser.getAttributeValue(null, "properties").orEmpty(),
                            )
                        }
                    }
                    "spine" -> ncxId = parser.getAttributeValue(null, "toc")
                    "creator" -> readText(parser)?.let { authors += it }
                    "meta" -> if (parser.getAttributeValue(null, "name") == "cover") {
                        coverId = parser.getAttributeValue(null, "content")
                    }
                    "itemref" -> parser.getAttributeValue(null, "idref")?.let { spineIds += it }
                }
            }
            event = parser.next()
        }
        val spine = spineIds.mapNotNull { manifest[it] }
        if (spine.isEmpty()) throw BookOpenException("This EPUB has no chapters")
        return PackageFile(manifest, spine, ncxId, authors.joinToString(AUTHOR_SEPARATOR).ifEmpty { null }, coverId)
    }

    /** The text of the element the parser is on; null if it is empty or holds other elements. */
    private fun readText(parser: XmlPullParser): String? =
        try {
            parser.nextText().trim().ifEmpty { null }
        } catch (error: XmlPullParserException) {
            null
        }

    private fun readChapters(
        zip: ZipFile,
        book: PackageFile,
        packageDirectory: String,
        firstPageOf: Map<String, Int>,
        pageCount: Int,
    ): List<Chapter> {
        val navItem = book.manifest.values.firstOrNull { NAV_PROPERTY in it.properties.split(' ') }
        val ncxItem = book.ncxId?.let { book.manifest[it] }
            ?: book.manifest.values.firstOrNull { it.mediaType == NCX_MEDIA_TYPE }

        var directory = packageDirectory
        var entries: List<TocEntry> = emptyList()
        if (navItem != null) {
            val path = resolve(packageDirectory, navItem.href)
            directory = path.substringBeforeLast('/', "")
            entries = parseNavigation(zip.readEntry(path)?.toString(Charsets.UTF_8).orEmpty())
        }
        if (entries.isEmpty() && ncxItem != null) {
            val path = resolve(packageDirectory, ncxItem.href)
            directory = path.substringBeforeLast('/', "")
            entries = zip.readEntry(path)?.let { parseNcx(it) }.orEmpty()
        }
        return entries.mapNotNull { entry ->
            val page = firstPageOf[resolve(directory, entry.href)] ?: return@mapNotNull null
            if (page >= pageCount) null else Chapter(title = entry.title, pageIndex = page, level = entry.level)
        }
    }

    /** The EPUB 3 navigation document: the list of links inside its table of contents `nav` element. */
    private fun parseNavigation(html: String): List<TocEntry> {
        val blocks = NAV_BLOCK.findAll(html).toList()
        val block = blocks.firstOrNull { it.groupValues[1].contains("toc", ignoreCase = true) }
            ?: blocks.firstOrNull()
            ?: return emptyList()

        val entries = ArrayList<TocEntry>()
        var depth = 0
        var href: String? = null
        val title = StringBuilder()
        for (token in NAV_TOKEN.findAll(block.groupValues[2])) {
            val tag = token.groupValues[2].lowercase()
            if (tag.isEmpty()) {
                if (href != null) title.append(token.groupValues[4])
                continue
            }
            val closing = token.groupValues[1] == "/"
            when {
                tag == "ol" -> depth += if (closing) -1 else 1
                tag == "a" && !closing -> {
                    href = HREF.find(token.groupValues[3])?.groupValues?.get(2)
                    title.clear()
                }
                tag == "a" && closing -> {
                    val target = href
                    val text = htmlText.collapse(htmlText.decode(title.toString()))
                    if (target != null && text.isNotEmpty()) entries += TocEntry(text, target, maxOf(depth - 1, 0))
                    href = null
                }
            }
        }
        return entries
    }

    /** The EPUB 2 table of contents (NCX file): nested `navPoint` elements, each with a label and a target. */
    private fun parseNcx(bytes: ByteArray): List<TocEntry> {
        val entries = ArrayList<TocEntry>()
        val parser = newParser(bytes)
        var depth = 0
        var label: String? = null
        var inText = false
        val text = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (localName(parser.name)) {
                    "navPoint" -> depth++
                    "text" -> {
                        inText = true
                        text.clear()
                    }
                    "content" -> {
                        val source = parser.getAttributeValue(null, "src")
                        val title = label
                        if (source != null && !title.isNullOrBlank()) {
                            entries += TocEntry(title, source, maxOf(depth - 1, 0))
                        }
                        label = null
                    }
                }
                XmlPullParser.TEXT -> if (inText) text.append(parser.text)
                XmlPullParser.END_TAG -> when (localName(parser.name)) {
                    "text" -> {
                        if (inText) label = htmlText.collapse(text.toString())
                        inText = false
                    }
                    "navPoint" -> depth--
                }
            }
            event = parser.next()
        }
        return entries
    }

    private fun newParser(bytes: ByteArray): XmlPullParser {
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), null)
        return parser
    }

    /** The name without its namespace prefix, for example "title" for "dc:title". */
    private fun localName(name: String?): String = name.orEmpty().substringAfter(':')

    /** The full path inside the ZIP of the file [href] points to, seen from [directory]. */
    private fun resolve(directory: String, href: String): String {
        val decoded = Uri.decode(href.substringBefore('#').substringBefore('?'))
        val joined = when {
            decoded.startsWith("/") -> decoded.removePrefix("/")
            directory.isEmpty() -> decoded
            else -> "$directory/$decoded"
        }
        val segments = ArrayList<String>()
        for (part in joined.split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> if (segments.isNotEmpty()) segments.removeAt(segments.lastIndex)
                else -> segments += part
            }
        }
        return segments.joinToString("/")
    }

    private fun ZipFile.entryFor(path: String): ZipEntry? = getEntry(path) ?: getEntry(Uri.decode(path))

    private fun ZipFile.readEntry(path: String): ByteArray? =
        entryFor(path)?.let { entry -> getInputStream(entry).use { it.readBytes() } }

    private companion object {
        const val AUTHOR_SEPARATOR = ", "
        const val COVER_IMAGE_PROPERTY = "cover-image"
        const val IMAGE_MEDIA_PREFIX = "image/"
        const val CONTAINER_PATH = "META-INF/container.xml"
        const val XHTML_MEDIA_TYPE = "application/xhtml+xml"
        const val HTML_MEDIA_TYPE = "text/html"
        const val NCX_MEDIA_TYPE = "application/x-dtbncx+xml"
        const val NAV_PROPERTY = "nav"

        val NAV_BLOCK = Regex("(?is)<nav\\b([^>]*)>(.*?)</nav>")
        val NAV_TOKEN = Regex("(?is)<(/?)(ol|a)\\b([^>]*)>|([^<]+)")
        val HREF = Regex("(?is)\\bhref\\s*=\\s*([\"'])(.*?)\\1")
    }
}
