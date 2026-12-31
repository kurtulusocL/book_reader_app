package com.kurtulusocl.bookreader.ui.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kurtulusocl.bookreader.R
import com.kurtulusocl.bookreader.speech.PlaybackState

/**
 * Lets the user choose the language of the book (if it was guessed wrong) and the voice that reads it.
 * The list of voices is the one installed on the phone, so better voices can be installed in the phone's
 * speech settings and show up here.
 */
@Composable
fun VoiceLanguageDialog(
    state: PlaybackState,
    languages: List<LanguageOption>,
    onLanguage: (String) -> Unit,
    onVoice: (String?) -> Unit,
    onSpeechSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val onlineLabel = stringResource(R.string.voice_online)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.voice_dialog_title)) },
        text = {
            LazyColumn {
                item { SectionTitle(stringResource(R.string.voice_language_title)) }
                item {
                    Text(
                        text = stringResource(R.string.voice_language_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(languages, key = { it.tag }) { language ->
                    ChoiceRow(
                        label = language.label,
                        selected = language.tag == state.languageTag,
                        onClick = { onLanguage(language.tag) },
                    )
                }
                item { SectionTitle(stringResource(R.string.voice_voice_title)) }
                item {
                    ChoiceRow(
                        label = stringResource(R.string.voice_automatic),
                        selected = state.voiceName == null,
                        onClick = { onVoice(null) },
                    )
                }
                items(state.voices, key = { it.name }) { voice ->
                    val label = if (voice.isOnline) {
                        "${voice.localeLabel} · ${voice.name} ($onlineLabel)"
                    } else {
                        "${voice.localeLabel} · ${voice.name}"
                    }
                    ChoiceRow(
                        label = label,
                        selected = state.voiceName == voice.name,
                        onClick = { onVoice(voice.name) },
                    )
                }
                item {
                    TextButton(onClick = onSpeechSettings) {
                        Text(stringResource(R.string.voice_settings))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun ChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(text = label, modifier = Modifier.weight(1f))
    }
}
