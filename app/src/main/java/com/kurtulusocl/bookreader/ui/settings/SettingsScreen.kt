package com.kurtulusocl.bookreader.ui.settings

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.integerArrayResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.kurtulusocl.bookreader.R
import com.kurtulusocl.bookreader.backup.BackupManager
import com.kurtulusocl.bookreader.settings.AppSettings
import com.kurtulusocl.bookreader.settings.PronunciationList
import com.kurtulusocl.bookreader.settings.ThemeMode
import com.kurtulusocl.bookreader.ui.theme.Spacing

/** The app's settings: the theme, the headset buttons, the pronunciation list, backup and help for listening with the screen off. */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    pronunciation: PronunciationList,
    backup: BackupManager,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val themeMode by settings.themeMode.collectAsState()
    val headsetEnabled by settings.headsetButtonsEnabled.collectAsState()
    val pressWindowMs by settings.headsetPressWindowMs.collectAsState()
    val skipOptions by settings.textSkipOptions.collectAsState()
    val context = LocalContext.current
    val unrestricted = rememberBatteryUnrestricted(context)

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.Large)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Spacing.Medium),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
        ) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
            }
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        SectionTitle(stringResource(R.string.theme_title))
        ThemeChoice(R.string.theme_system, ThemeMode.SYSTEM, themeMode, settings::setThemeMode)
        ThemeChoice(R.string.theme_light, ThemeMode.LIGHT, themeMode, settings::setThemeMode)
        ThemeChoice(R.string.theme_dark, ThemeMode.DARK, themeMode, settings::setThemeMode)

        SectionTitle(stringResource(R.string.headset_title))
        Text(
            text = stringResource(R.string.headset_message),
            style = MaterialTheme.typography.bodyMedium,
        )
        SwitchRow(
            title = stringResource(R.string.headset_enabled_title),
            message = stringResource(R.string.headset_enabled_message),
            checked = headsetEnabled,
            onCheckedChange = settings::setHeadsetButtonsEnabled,
        )
        Text(
            text = stringResource(R.string.headset_press_window_title),
            style = MaterialTheme.typography.titleSmall,
        )
        // The labels follow the order of the times in config.xml.
        integerArrayResource(R.array.headset_press_window_options_ms)
            .zip(stringArrayResource(R.array.headset_press_window_labels))
            .forEach { (windowMs, label) ->
                PressWindowChoice(
                    label = label,
                    selected = windowMs == pressWindowMs,
                    enabled = headsetEnabled,
                    onChoose = { settings.setHeadsetPressWindowMs(windowMs) },
                )
            }

        SectionTitle(stringResource(R.string.skip_title))
        Text(
            text = stringResource(R.string.skip_message),
            style = MaterialTheme.typography.bodyMedium,
        )
        SwitchRow(
            title = stringResource(R.string.skip_urls_title),
            message = stringResource(R.string.skip_urls_message),
            checked = skipOptions.skipUrls,
            onCheckedChange = settings::setSkipUrls,
        )
        SwitchRow(
            title = stringResource(R.string.skip_headers_title),
            message = stringResource(R.string.skip_headers_message),
            checked = skipOptions.skipHeadersFooters,
            onCheckedChange = settings::setSkipHeadersFooters,
        )
        SwitchRow(
            title = stringResource(R.string.skip_footnotes_title),
            message = stringResource(R.string.skip_footnotes_message),
            checked = skipOptions.skipFootnotes,
            onCheckedChange = settings::setSkipFootnotes,
        )

        SectionTitle(stringResource(R.string.pronunciation_title))
        PronunciationSection(pronunciation)

        SectionTitle(stringResource(R.string.backup_title))
        BackupSection(backup)

        SectionTitle(stringResource(R.string.background_title))
        Text(
            text = stringResource(R.string.background_message),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(
                if (unrestricted) R.string.background_status_ok else R.string.background_status_restricted,
            ),
            style = MaterialTheme.typography.labelLarge,
            color = if (unrestricted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Small)) {
            OutlinedButton(onClick = { BatterySettings.openBatteryOptimization(context) }) {
                Text(stringResource(R.string.background_open_battery))
            }
            OutlinedButton(onClick = { BatterySettings.openAppDetails(context) }) {
                Text(stringResource(R.string.background_open_app))
            }
        }
    }
}

/** The pronunciation rules: how to add one, and the list of the rules with a button to remove each. */
@Composable
private fun PronunciationSection(pronunciation: PronunciationList) {
    val rules by pronunciation.rules.collectAsState()
    var written by rememberSaveable { mutableStateOf("") }
    var spoken by rememberSaveable { mutableStateOf("") }
    var limitReached by remember { mutableStateOf(false) }

    Text(
        text = stringResource(R.string.pronunciation_message),
        style = MaterialTheme.typography.bodyMedium,
    )
    OutlinedTextField(
        value = written,
        onValueChange = { written = it.take(pronunciation.maxTextChars) },
        label = { Text(stringResource(R.string.pronunciation_from_hint)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = spoken,
        onValueChange = { spoken = it.take(pronunciation.maxTextChars) },
        label = { Text(stringResource(R.string.pronunciation_to_hint)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedButton(
        onClick = {
            if (pronunciation.add(written, spoken)) {
                written = ""
                spoken = ""
                limitReached = false
            } else {
                limitReached = true
            }
        },
        enabled = written.isNotBlank(),
    ) {
        Text(stringResource(R.string.pronunciation_add))
    }
    if (limitReached) {
        Text(
            text = stringResource(R.string.pronunciation_limit),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
    rules.forEach { rule ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (rule.spoken.isEmpty()) {
                    stringResource(R.string.pronunciation_rule_silent, rule.written)
                } else {
                    stringResource(R.string.pronunciation_rule, rule.written, rule.spoken)
                },
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { pronunciation.remove(rule) }) {
                Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.pronunciation_remove))
            }
        }
    }
}

/** A line with a title, a short explanation and a switch; the whole line can be tapped. */
@Composable
private fun SwitchRow(
    title: String,
    message: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(text = message, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = Spacing.Medium),
    )
}

@Composable
private fun ThemeChoice(
    labelRes: Int,
    mode: ThemeMode,
    current: ThemeMode,
    onChoose: (ThemeMode) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChoose(mode) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
    ) {
        RadioButton(selected = mode == current, onClick = { onChoose(mode) })
        Text(text = stringResource(labelRes), modifier = Modifier.weight(1f))
    }
}

@Composable
private fun PressWindowChoice(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onChoose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onChoose),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
    ) {
        RadioButton(selected = selected, onClick = onChoose, enabled = enabled)
        Text(text = label, modifier = Modifier.weight(1f))
    }
}

/** Whether the battery is unrestricted for the app; read again every time the user comes back from the phone's settings. */
@Composable
private fun rememberBatteryUnrestricted(context: Context): Boolean {
    var unrestricted by remember { mutableStateOf(BatterySettings.isUnrestricted(context)) }
    DisposableEffect(context) {
        val lifecycle = context.findActivity()?.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) unrestricted = BatterySettings.isUnrestricted(context)
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }
    return unrestricted
}

private tailrec fun Context.findActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
