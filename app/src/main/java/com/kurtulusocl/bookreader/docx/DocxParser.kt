package com.kurtulusocl.bookreader.docx

import android.net.Uri
import android.util.Xml
import com.kurtulusocl.bookreader.text.BookOpenException
import com.kurtulusocl.bookreader.text.Chapter
import com.kurtulusocl.bookreader.text.TextPaginator
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile

/**
 * Reads a Word (.docx) document with the platform's own ZIP and XML parsers. The text of the main document is read
 * paragraph by paragraph, in order, table cells included. Footnotes, headers and footers live in other files and are
 * not read, so they are never spoken. Headings (by their style) start a new page and make the list of chapters.
 */
internal class DocxParser(private val paginator: TextPaginator) {

    class Result(val pages: List<String>, val chapters: List<Chapter>, val author: String?)

    /** One paragraph of the document; [headingLevel] is 0 for a top level heading and null for body text. */
    private class Block(val text: String, val headingLevel: Int?)

    /** A paragraph that is being read; paragraphs can be nested (a text box inside a paragraph). */
    private class OpenParagraph(var styleId: String? = null, var outlineLevel: Int? = null) {
        val text = StringBuilder()
    }

    fun parse(file: File): Result = ZipFile(file).use { zip ->
        val documentPath = findDocumentPath(zip)
        val directory = documentPath.substringBeforeLast('/', "")
        val styleLevels = zip.getEntry(joined(directory, STYLES_FILE))
            ?.let { entry -> zip.getInputStream(entry).use(::readStyleLevels) }
            .orEmpty()
        val blocks = zip.getInputStream(zip.getEntry(documentPath)).use { readBlocks(it, styleLevels) }

        val pages = ArrayList<String>()
        val chapters = ArrayList<Chapter>()
        val section = ArrayList<String>()
        var sectionHeading: Block? = null

        fun closeSection() {
            if (section.isEmpty()) return
            val firstPage = pages.size
            pages += paginator.paginate(section.toList())
            sectionHeading?.let { heading ->
                if (pages.size > firstPage) chapters += Chapter(heading.text, firstPage, heading.headingLevel ?: 0)
            }
            section.clear()
            sectionHeading = null
        }

        for (block in blocks) {
            // Every heading starts a new section, so the chapter list can point at the page where it begins.
            if (block.headingLevel != null) {
                closeSection()
                sectionHeading = block
            }
            section += block.text
        }
        closeSection()

        val author = try {
            readAuthor(zip)
        } catch (error: Exception) {
            // A damaged properties file only means the document has no author.
            null
        }
        Result(pages, chapters, author)
    }

    private fun findDocumentPath(zip: ZipFile): String {
        val fromRelations = zip.getEntry(RELATIONS_PATH)?.let { entry ->
            zip.getInputStream(entry).use { input ->
                val parser = newParser(input)
                var target: String? = null
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT && target == null) {
                    if (event == XmlPullParser.START_TAG && localName(parser.name) == "Relationship" &&
                        attribute(parser, "Type")?.endsWith(OFFICE_DOCUMENT_TYPE) == true
                    ) {
                        target = attribute(parser, "Target")
                    }
                    event = parser.next()
                }
                target?.removePrefix("/")
            }
        }
        val path = fromRelations ?: DEFAULT_DOCUMENT_PATH
        if (zip.getEntry(path) == null) throw BookOpenException("This file is not a Word document")
        return path
    }

    /** Style id to heading level (0 for "Title" and "Heading 1"), for the styles that are headings. */
    private fun readStyleLevels(input: InputStream): Map<String, Int> {
        val levels = HashMap<String, Int>()
        val parser = newParser(input)
        var styleId: String? = null
        var nameLevel: Int? = null
        var outlineLevel: Int? = null
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (localName(parser.name)) {
                    "style" -> {
                        styleId = attribute(parser, "styleId")
                        nameLevel = null
                        outlineLevel = null
                    }
                    "name" -> if (styleId != null) nameLevel = headingLevelOfName(attribute(parser, "val"))
                    "outlineLvl" -> if (styleId != null) outlineLevel = outlineLevelOf(attribute(parser, "val"))
                }
                XmlPullParser.END_TAG -> if (localName(parser.name) == "style") {
                    val id = styleId
                    val level = nameLevel ?: outlineLevel
                    if (id != null && level != null) levels[id] = level
                    styleId = null
                }
            }
            event = parser.next()
        }
        return levels
    }

    private fun readBlocks(input: InputStream, styleLevels: Map<String, Int>): List<Block> {
        val blocks = ArrayList<Block>()
        val open = ArrayList<OpenParagraph>()
        var fallbackDepth = 0
        var hidden = false
        val parser = newParser(input)
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (localName(parser.name)) {
                    // Word stores a drawing twice, as a choice and as a fallback; only the choice is read.
                    "Fallback" -> fallbackDepth++
                    "p" -> if (fallbackDepth == 0) open += OpenParagraph()
                    "pStyle" -> open.lastOrNull()?.styleId = attribute(parser, "val")
                    "outlineLvl" -> open.lastOrNull()?.outlineLevel = outlineLevelOf(attribute(parser, "val"))
                    "r" -> hidden = false
                    "vanish" -> {
                        val value = attribute(parser, "val")
                        hidden = value == null || value !in FALSE_VALUES
                    }
                    "t" -> {
                        val paragraph = if (fallbackDepth == 0) open.lastOrNull() else null
                        val text = parser.nextText()
                        if (paragraph != null && !hidden) paragraph.text.append(text)
                    }
                    "tab", "br", "cr" -> if (fallbackDepth == 0) open.lastOrNull()?.text?.append(' ')
                    "noBreakHyphen" -> if (fallbackDepth == 0) open.lastOrNull()?.text?.append('-')
                }
                XmlPullParser.END_TAG -> when (localName(parser.name)) {
                    "Fallback" -> fallbackDepth--
                    "p" -> if (fallbackDepth == 0 && open.isNotEmpty()) {
                        val paragraph = open.removeAt(open.lastIndex)
                        val text = tidy(paragraph.text.toString())
                        if (text.isNotEmpty()) {
                            val level = paragraph.outlineLevel ?: paragraph.styleId?.let(styleLevels::get)
                            blocks += Block(text, level)
                        }
                    }
                }
            }
            event = parser.next()
        }
        return blocks
    }

    private fun readAuthor(zip: ZipFile): String? {
        val entry = zip.getEntry(CORE_PROPERTIES_PATH) ?: return null
        return zip.getInputStream(entry).use { input ->
            val parser = newParser(input)
            var author: String? = null
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT && author == null) {
                if (event == XmlPullParser.START_TAG && localName(parser.name) == "creator") {
                    author = parser.nextText().trim().ifEmpty { null }
                }
                event = parser.next()
            }
            author
        }
    }

    private fun tidy(raw: String): String =
        raw.replace(INVISIBLE_CHARS, "").replace(WHITESPACE_RUN, " ").trim()

    private fun headingLevelOfName(name: String?): Int? {
        val lowered = name?.trim()?.lowercase() ?: return null
        if (lowered == TITLE_STYLE_NAME) return 0
        val digits = HEADING_STYLE_NAME.matchEntire(lowered)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        return (digits - 1).coerceAtLeast(0)
    }

    /** Word counts outline levels from 0; 9 means body text. */
    private fun outlineLevelOf(value: String?): Int? = value?.toIntOrNull()?.takeIf { it in 0 until BODY_OUTLINE_LEVEL }

    private fun newParser(input: InputStream): XmlPullParser {
        val parser = Xml.newPullParser()
        parser.setInput(input, null)
        return parser
    }

    /** The name without its namespace prefix, for example "p" for "w:p". */
    private fun localName(name: String?): String = name.orEmpty().substringAfter(':')

    /** The value of the attribute whatever its namespace prefix is, for example "val" for "w:val". */
    private fun attribute(parser: XmlPullParser, name: String): String? {
        for (index in 0 until parser.attributeCount) {
            if (localName(parser.getAttributeName(index)) == name) return parser.getAttributeValue(index)
        }
        return null
    }

    private fun joined(directory: String, name: String): String =
        Uri.decode(if (directory.isEmpty()) name else "$directory/$name")

    private companion object {
        const val RELATIONS_PATH = "_rels/.rels"
        const val OFFICE_DOCUMENT_TYPE = "/officeDocument"
        const val DEFAULT_DOCUMENT_PATH = "word/document.xml"
        const val STYLES_FILE = "styles.xml"
        const val CORE_PROPERTIES_PATH = "docProps/core.xml"
        const val TITLE_STYLE_NAME = "title"
        const val BODY_OUTLINE_LEVEL = 9
        val HEADING_STYLE_NAME = Regex("heading (\\d)")
        val FALSE_VALUES = setOf("0", "false", "off")
        val INVISIBLE_CHARS = Regex("[\\u00AD\\u200B\\uFEFF]")
        val WHITESPACE_RUN = Regex("[ \\t\\u00A0\\r\\n]+")
    }
}
