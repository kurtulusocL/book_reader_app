package com.kurtulusocl.bookreader.backup

import com.kurtulusocl.bookreader.data.BookFormat
import com.kurtulusocl.bookreader.data.BookIdentity
import com.kurtulusocl.bookreader.settings.PronunciationRule
import com.kurtulusocl.bookreader.settings.ThemeMode
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Turns a backup into text (JSON) and back. A value that is missing is read as "not in the backup", and entries this
 * version does not know (for example a book of a kind added by a newer version) are skipped, so a backup of another
 * version of the app can still be read as far as it makes sense.
 */
class BackupCodec {

    fun encode(content: BackupContent): String {
        val root = JSONObject()
            .put(KEY_APP, APP_MARK)
            .put(KEY_VERSION, VERSION)
            .put(KEY_CREATED, content.createdAt)
            .put(KEY_BOOKS, JSONArray(content.books.map(::bookToJson)))
        content.settings?.let { root.put(KEY_SETTINGS, settingsToJson(it)) }
        return root.toString()
    }

    /**
     * @throws BackupException when the text is not a backup of this app ([BackupException.Reason.NOT_A_BACKUP]) or was
     * made by a newer version ([BackupException.Reason.TOO_NEW]).
     */
    fun decode(text: String): BackupContent {
        try {
            val root = JSONObject(text)
            if (root.optString(KEY_APP) != APP_MARK) throw BackupException(BackupException.Reason.NOT_A_BACKUP)
            val version = root.optInt(KEY_VERSION, NO_VERSION)
            if (version <= NO_VERSION) throw BackupException(BackupException.Reason.NOT_A_BACKUP)
            if (version > VERSION) throw BackupException(BackupException.Reason.TOO_NEW)
            return BackupContent(
                createdAt = root.optLong(KEY_CREATED, 0L),
                books = root.optJSONArray(KEY_BOOKS)?.objects()?.mapNotNull(::bookFromJson).orEmpty(),
                settings = root.optJSONObject(KEY_SETTINGS)?.let(::settingsFromJson),
            )
        } catch (error: JSONException) {
            throw BackupException(BackupException.Reason.NOT_A_BACKUP, error)
        }
    }

    // ---- books ----

    private fun bookToJson(book: BackupBook): JSONObject {
        val json = JSONObject()
            .put(KEY_NAME, book.identity.displayName)
            .put(KEY_FORMAT, book.identity.format.name)
            .put(KEY_FINISHED, book.finished)
            .put(KEY_BOOKMARKS, JSONArray(book.bookmarks.map(::bookmarkToJson)))
        book.language?.let { json.put(KEY_LANGUAGE, it) }
        book.position?.let { json.put(KEY_POSITION, positionToJson(it)) }
        return json
    }

    private fun bookFromJson(json: JSONObject): BackupBook? {
        val format = BookFormat.entries.firstOrNull { it.name == json.optString(KEY_FORMAT) } ?: return null
        val name = json.optString(KEY_NAME).takeIf { it.isNotEmpty() } ?: return null
        return BackupBook(
            identity = BookIdentity(name, format),
            language = json.optStringOrNull(KEY_LANGUAGE),
            finished = json.optBoolean(KEY_FINISHED, false),
            position = json.optJSONObject(KEY_POSITION)?.let(::positionFromJson),
            bookmarks = json.optJSONArray(KEY_BOOKMARKS)?.objects()?.map(::bookmarkFromJson).orEmpty(),
        )
    }

    private fun positionToJson(position: BackupPosition): JSONObject =
        JSONObject()
            .put(KEY_PAGE, position.pageIndex)
            .put(KEY_OFFSET, position.charOffset)
            .put(KEY_UPDATED, position.updatedAt)

    private fun positionFromJson(json: JSONObject): BackupPosition =
        BackupPosition(json.getInt(KEY_PAGE), json.getInt(KEY_OFFSET), json.optLong(KEY_UPDATED, 0L))

    private fun bookmarkToJson(bookmark: BackupBookmark): JSONObject =
        JSONObject()
            .put(KEY_PAGE, bookmark.pageIndex)
            .put(KEY_OFFSET, bookmark.charOffset)
            .put(KEY_SNIPPET, bookmark.snippet)
            .put(KEY_CREATED, bookmark.createdAt)

    private fun bookmarkFromJson(json: JSONObject): BackupBookmark =
        BackupBookmark(
            pageIndex = json.getInt(KEY_PAGE),
            charOffset = json.getInt(KEY_OFFSET),
            snippet = json.optString(KEY_SNIPPET),
            createdAt = json.optLong(KEY_CREATED, 0L),
        )

    // ---- settings ----

    private fun settingsToJson(settings: BackupSettings): JSONObject {
        val json = JSONObject()
        settings.themeMode?.let { json.put(KEY_THEME, it.name) }
        settings.headsetButtonsEnabled?.let { json.put(KEY_HEADSET_BUTTONS, it) }
        settings.headsetPressWindowMs?.let { json.put(KEY_HEADSET_WINDOW, it) }
        settings.skipUrls?.let { json.put(KEY_SKIP_URLS, it) }
        settings.skipHeadersFooters?.let { json.put(KEY_SKIP_HEADERS, it) }
        settings.skipFootnotes?.let { json.put(KEY_SKIP_FOOTNOTES, it) }
        settings.speechRate?.let { json.put(KEY_SPEECH_RATE, it.toDouble()) }
        settings.pronunciation?.let { rules ->
            json.put(
                KEY_PRONUNCIATION,
                JSONArray(rules.map { JSONObject().put(KEY_WRITTEN, it.written).put(KEY_SPOKEN, it.spoken) }),
            )
        }
        return json
    }

    private fun settingsFromJson(json: JSONObject): BackupSettings =
        BackupSettings(
            themeMode = json.optStringOrNull(KEY_THEME)?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } },
            headsetButtonsEnabled = json.optBooleanOrNull(KEY_HEADSET_BUTTONS),
            headsetPressWindowMs = json.optIntOrNull(KEY_HEADSET_WINDOW),
            skipUrls = json.optBooleanOrNull(KEY_SKIP_URLS),
            skipHeadersFooters = json.optBooleanOrNull(KEY_SKIP_HEADERS),
            skipFootnotes = json.optBooleanOrNull(KEY_SKIP_FOOTNOTES),
            speechRate = json.optDoubleOrNull(KEY_SPEECH_RATE)?.toFloat(),
            pronunciation = json.optJSONArray(KEY_PRONUNCIATION)?.objects()?.map {
                PronunciationRule(it.getString(KEY_WRITTEN), it.getString(KEY_SPOKEN))
            },
        )

    // ---- helpers ----

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotEmpty() } else null

    private fun JSONObject.optBooleanOrNull(key: String): Boolean? =
        if (has(key) && !isNull(key)) getBoolean(key) else null

    private fun JSONObject.optIntOrNull(key: String): Int? =
        if (has(key) && !isNull(key)) getInt(key) else null

    private fun JSONObject.optDoubleOrNull(key: String): Double? =
        if (has(key) && !isNull(key)) getDouble(key) else null

    private companion object {
        // The marks of the file format. They are written into every backup, so they never change.
        const val APP_MARK = "bookreader-backup"
        const val VERSION = 1
        const val NO_VERSION = 0
        const val KEY_APP = "app"
        const val KEY_VERSION = "version"
        const val KEY_CREATED = "createdAt"
        const val KEY_BOOKS = "books"
        const val KEY_SETTINGS = "settings"
        const val KEY_NAME = "name"
        const val KEY_FORMAT = "format"
        const val KEY_LANGUAGE = "language"
        const val KEY_FINISHED = "finished"
        const val KEY_POSITION = "position"
        const val KEY_BOOKMARKS = "bookmarks"
        const val KEY_PAGE = "page"
        const val KEY_OFFSET = "charOffset"
        const val KEY_UPDATED = "updatedAt"
        const val KEY_SNIPPET = "snippet"
        const val KEY_THEME = "themeMode"
        const val KEY_HEADSET_BUTTONS = "headsetButtonsEnabled"
        const val KEY_HEADSET_WINDOW = "headsetPressWindowMs"
        const val KEY_SKIP_URLS = "skipUrls"
        const val KEY_SKIP_HEADERS = "skipHeadersFooters"
        const val KEY_SKIP_FOOTNOTES = "skipFootnotes"
        const val KEY_SPEECH_RATE = "speechRate"
        const val KEY_PRONUNCIATION = "pronunciation"
        const val KEY_WRITTEN = "written"
        const val KEY_SPOKEN = "spoken"
    }
}
