package com.kurtulusocl.bookreader.settings

import android.content.Context
import androidx.core.content.edit
import com.kurtulusocl.bookreader.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** One rule of the pronunciation list: [written] is spoken as [spoken] (which may be empty, to skip it). */
data class PronunciationRule(val written: String, val spoken: String)

/**
 * The user's pronunciation rules, kept in the app's private preferences. They apply to every book and language and
 * only change the text that is handed to the speech engine, never the text on the screen.
 *
 * A rule matches whole words, letter case ignored: "Dr." matches "Dr. Smith" and "dr. smith" but not the "dr" of
 * "drive". The replacement is made in one pass, so the spoken text of one rule is never changed by another.
 */
class PronunciationList(context: Context) {

    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(
        appContext.getString(R.string.app_settings_file_name),
        Context.MODE_PRIVATE,
    )
    private val maxRules = appContext.resources.getInteger(R.integer.pronunciation_max_rules)
    private val maxChars = appContext.resources.getInteger(R.integer.pronunciation_max_chars)

    private val mutableRules = MutableStateFlow(read())
    private var matcher: Matcher? = compile(mutableRules.value)

    /** The rules, in the order they were added. */
    val rules: StateFlow<List<PronunciationRule>> = mutableRules.asStateFlow()

    /** The most characters a rule's texts can have. */
    val maxTextChars: Int get() = maxChars

    /** True when no more rules can be added. */
    val isFull: Boolean get() = mutableRules.value.size >= maxRules

    /**
     * Adds a rule; a rule for the same written text (letter case ignored) is replaced. False when [written] is
     * blank or the list is full and the rule would be a new one.
     */
    fun add(written: String, spoken: String): Boolean {
        val rule = PronunciationRule(written.trim().take(maxChars), spoken.trim().take(maxChars))
        if (rule.written.isEmpty()) return false
        val current = mutableRules.value
        val index = current.indexOfFirst { it.written.equals(rule.written, ignoreCase = true) }
        if (index < 0 && isFull) return false
        update(if (index < 0) current + rule else current.toMutableList().also { it[index] = rule })
        return true
    }

    /**
     * Makes [rules] the whole list, for example when a backup is restored. Rules are trimmed and shortened as in [add],
     * blank ones and repeated ones (letter case ignored, the last wins) are dropped, and only as many as fit are kept.
     */
    fun replaceAll(rules: List<PronunciationRule>) {
        val cleaned = LinkedHashMap<String, PronunciationRule>()
        for (rule in rules) {
            val written = rule.written.trim().take(maxChars)
            if (written.isEmpty()) continue
            cleaned.remove(written.lowercase())
            cleaned[written.lowercase()] = PronunciationRule(written, rule.spoken.trim().take(maxChars))
        }
        update(cleaned.values.take(maxRules))
    }

    fun remove(rule: PronunciationRule) {
        update(mutableRules.value - rule)
    }

    /** [text] as it is to be spoken. */
    fun apply(text: String): String = matcher?.replace(text) ?: text

    private fun update(rules: List<PronunciationRule>) {
        preferences.edit { putString(KEY_RULES, write(rules)) }
        matcher = compile(rules)
        mutableRules.value = rules
    }

    private fun read(): List<PronunciationRule> {
        val stored = preferences.getString(KEY_RULES, null) ?: return emptyList()
        return try {
            val array = JSONArray(stored)
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                PronunciationRule(item.getString(KEY_WRITTEN), item.getString(KEY_SPOKEN))
            }
        } catch (error: JSONException) {
            // Damaged data only means the list starts empty.
            emptyList()
        }
    }

    private fun write(rules: List<PronunciationRule>): String =
        JSONArray(
            rules.map { JSONObject().put(KEY_WRITTEN, it.written).put(KEY_SPOKEN, it.spoken) },
        ).toString()

    /** All rules in one expression, so a text is searched once and replaced words are never replaced again. */
    private class Matcher(val regex: Regex, val spokenFor: Map<String, String>) {
        fun replace(text: String): String =
            regex.replace(text) { match -> spokenFor[match.value.lowercase()] ?: match.value }
    }

    private fun compile(rules: List<PronunciationRule>): Matcher? {
        if (rules.isEmpty()) return null
        // Longer texts first, so "Dr. Prof." is tried before "Dr.".
        val ordered = rules.sortedByDescending { it.written.length }
        val pattern = ordered.joinToString("|") { "(?:" + wholeWord(it.written) + ")" }
        val regex = Regex(pattern, setOf(RegexOption.IGNORE_CASE))
        return Matcher(regex, rules.associate { it.written.lowercase() to it.spoken })
    }

    /** The text as a pattern that cannot start or end in the middle of a word. */
    private fun wholeWord(written: String): String {
        val before = if (written.first().isLetterOrDigit()) "(?<![\\p{L}\\p{N}])" else ""
        val after = if (written.last().isLetterOrDigit()) "(?![\\p{L}\\p{N}])" else ""
        return before + Regex.escape(written) + after
    }

    private companion object {
        const val KEY_RULES = "pronunciation_rules"
        const val KEY_WRITTEN = "written"
        const val KEY_SPOKEN = "spoken"
    }
}
