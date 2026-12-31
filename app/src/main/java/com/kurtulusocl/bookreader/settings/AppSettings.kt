package com.kurtulusocl.bookreader.settings

import android.content.Context
import androidx.core.content.edit
import com.kurtulusocl.bookreader.R
import com.kurtulusocl.bookreader.text.TextSkipOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Which colors the app uses. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** The app's own settings, kept in its private preferences. */
class AppSettings(context: Context) {

    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(
        appContext.getString(R.string.app_settings_file_name),
        Context.MODE_PRIVATE,
    )

    private val mutableThemeMode = MutableStateFlow(readThemeMode())

    val themeMode: StateFlow<ThemeMode> = mutableThemeMode.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        preferences.edit { putString(KEY_THEME, mode.name) }
        mutableThemeMode.value = mode
    }

    // The headset settings start with the values of config.xml. Once the user changes one, the user's value is kept
    // and replaces the one of config.xml.
    private val mutableHeadsetButtonsEnabled = MutableStateFlow(
        preferences.getBoolean(KEY_HEADSET_BUTTONS, appContext.resources.getBoolean(R.bool.headset_buttons_enabled_default)),
    )
    private val mutableHeadsetPressWindowMs = MutableStateFlow(
        preferences.getInt(KEY_HEADSET_PRESS_WINDOW, appContext.resources.getInteger(R.integer.headset_press_window_ms)),
    )

    /** Whether the app takes over the headset buttons (single, double and triple press). */
    val headsetButtonsEnabled: StateFlow<Boolean> = mutableHeadsetButtonsEnabled.asStateFlow()

    /** The longest time in milliseconds between two presses that still belong to one group. */
    val headsetPressWindowMs: StateFlow<Int> = mutableHeadsetPressWindowMs.asStateFlow()

    fun setHeadsetButtonsEnabled(enabled: Boolean) {
        preferences.edit { putBoolean(KEY_HEADSET_BUTTONS, enabled) }
        mutableHeadsetButtonsEnabled.value = enabled
    }

    fun setHeadsetPressWindowMs(windowMs: Int) {
        preferences.edit { putInt(KEY_HEADSET_PRESS_WINDOW, windowMs) }
        mutableHeadsetPressWindowMs.value = windowMs
    }

    // The choices about text that is not read start with the values of config.xml as well.
    private val mutableTextSkipOptions = MutableStateFlow(
        TextSkipOptions(
            skipUrls = preferences.getBoolean(KEY_SKIP_URLS, appContext.resources.getBoolean(R.bool.skip_urls_default)),
            skipHeadersFooters = preferences.getBoolean(
                KEY_SKIP_HEADERS,
                appContext.resources.getBoolean(R.bool.skip_headers_footers_default),
            ),
            skipFootnotes = preferences.getBoolean(
                KEY_SKIP_FOOTNOTES,
                appContext.resources.getBoolean(R.bool.skip_footnotes_default),
            ),
        ),
    )

    /** What is left out of the text that is read aloud. A change applies when a book is opened again. */
    val textSkipOptions: StateFlow<TextSkipOptions> = mutableTextSkipOptions.asStateFlow()

    fun setSkipUrls(skip: Boolean) {
        preferences.edit { putBoolean(KEY_SKIP_URLS, skip) }
        mutableTextSkipOptions.update { it.copy(skipUrls = skip) }
    }

    fun setSkipHeadersFooters(skip: Boolean) {
        preferences.edit { putBoolean(KEY_SKIP_HEADERS, skip) }
        mutableTextSkipOptions.update { it.copy(skipHeadersFooters = skip) }
    }

    fun setSkipFootnotes(skip: Boolean) {
        preferences.edit { putBoolean(KEY_SKIP_FOOTNOTES, skip) }
        mutableTextSkipOptions.update { it.copy(skipFootnotes = skip) }
    }

    // The order and filter of the library list are not kept: every time the app starts the list is back to the
    // most recently listened to book first, and the choice only lasts while the app is open.
    private val mutableLibraryView = MutableStateFlow(LibraryView())

    /** The order and filter of the library list the user chose since the app started. */
    val libraryView: StateFlow<LibraryView> = mutableLibraryView.asStateFlow()

    fun setLibraryView(view: LibraryView) {
        mutableLibraryView.value = view
    }

    /** The version of what the app reads from book files that the books of the library were last read with. */
    var bookDetailsVersion: Int
        get() = preferences.getInt(KEY_BOOK_DETAILS_VERSION, 0)
        set(value) = preferences.edit { putInt(KEY_BOOK_DETAILS_VERSION, value) }

    /** True once the hint about background listening was shown, so it is shown only once. */
    var backgroundHintShown: Boolean
        get() = preferences.getBoolean(KEY_BACKGROUND_HINT, false)
        set(value) = preferences.edit { putBoolean(KEY_BACKGROUND_HINT, value) }

    private fun readThemeMode(): ThemeMode =
        preferences.getString(KEY_THEME, null)
            ?.let { stored -> ThemeMode.entries.firstOrNull { it.name == stored } }
            ?: ThemeMode.SYSTEM

    private companion object {
        const val KEY_THEME = "theme_mode"
        const val KEY_BACKGROUND_HINT = "background_hint_shown"
        const val KEY_HEADSET_BUTTONS = "headset_buttons_enabled"
        const val KEY_HEADSET_PRESS_WINDOW = "headset_press_window_ms"
        const val KEY_BOOK_DETAILS_VERSION = "book_details_version"
        const val KEY_SKIP_URLS = "skip_urls"
        const val KEY_SKIP_HEADERS = "skip_headers_footers"
        const val KEY_SKIP_FOOTNOTES = "skip_footnotes"
    }
}
