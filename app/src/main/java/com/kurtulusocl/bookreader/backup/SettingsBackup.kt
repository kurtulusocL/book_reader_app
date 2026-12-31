package com.kurtulusocl.bookreader.backup

import com.kurtulusocl.bookreader.settings.AppSettings
import com.kurtulusocl.bookreader.settings.PronunciationList
import com.kurtulusocl.bookreader.speech.PlaybackController

/** The part of a backup that belongs to the settings. */
interface SettingsBackup {

    /** The settings as they are now. */
    fun read(): BackupSettings

    /** Makes the settings in [settings] the current ones; the ones that are null stay as they are. Call it on the main thread. */
    fun restore(settings: BackupSettings)
}

/**
 * [SettingsBackup] over the settings of the app: the theme, the headset buttons, the text that is left out, the
 * speech speed and the pronunciation list. The voices are not kept, because voice names differ from phone to phone.
 *
 * @param speechRateRange the speech speeds the app offers; a speed outside it is brought into it.
 * @param pressWindowRange the shortest and the longest time between headset presses the app offers.
 */
class AppSettingsBackup(
    private val appSettings: AppSettings,
    private val pronunciation: PronunciationList,
    private val playback: PlaybackController,
    private val speechRateRange: ClosedFloatingPointRange<Float>,
    private val pressWindowRange: IntRange,
) : SettingsBackup {

    override fun read(): BackupSettings {
        val skip = appSettings.textSkipOptions.value
        return BackupSettings(
            themeMode = appSettings.themeMode.value,
            headsetButtonsEnabled = appSettings.headsetButtonsEnabled.value,
            headsetPressWindowMs = appSettings.headsetPressWindowMs.value,
            skipUrls = skip.skipUrls,
            skipHeadersFooters = skip.skipHeadersFooters,
            skipFootnotes = skip.skipFootnotes,
            speechRate = playback.state.value.speechRate,
            pronunciation = pronunciation.rules.value,
        )
    }

    override fun restore(settings: BackupSettings) {
        settings.themeMode?.let(appSettings::setThemeMode)
        settings.headsetButtonsEnabled?.let(appSettings::setHeadsetButtonsEnabled)
        settings.headsetPressWindowMs?.let { appSettings.setHeadsetPressWindowMs(it.coerceIn(pressWindowRange)) }
        settings.skipUrls?.let(appSettings::setSkipUrls)
        settings.skipHeadersFooters?.let(appSettings::setSkipHeadersFooters)
        settings.skipFootnotes?.let(appSettings::setSkipFootnotes)
        settings.speechRate?.let { playback.setSpeechRate(it.coerceIn(speechRateRange)) }
        settings.pronunciation?.let(pronunciation::replaceAll)
    }
}
