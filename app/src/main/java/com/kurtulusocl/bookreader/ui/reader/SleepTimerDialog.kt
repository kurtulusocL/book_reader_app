package com.kurtulusocl.bookreader.ui.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.kurtulusocl.bookreader.R
import com.kurtulusocl.bookreader.ui.theme.Spacing

/**
 * Lets the user pick how long the reading goes on before it pauses by itself, from the usual choices or any number
 * of minutes. Without a timer the reading goes on until the book ends.
 */
@Composable
fun SleepTimerDialog(
    presetMinutes: List<Int>,
    maxMinutes: Int,
    timerActive: Boolean,
    onSet: (minutes: Int) -> Unit,
    onTurnOff: () -> Unit,
    onDismiss: () -> Unit,
) {
    var custom by rememberSaveable { mutableStateOf("") }
    val customMinutes = custom.toIntOrNull()?.takeIf { it in 1..maxMinutes }

    fun startCustom() {
        if (customMinutes != null) onSet(customMinutes)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.menu_sleep_timer)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
                Text(
                    text = stringResource(R.string.sleep_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                presetMinutes.forEach { minutes ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSet(minutes) }
                            .padding(vertical = Spacing.Small),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.sleep_option_minutes, minutes))
                    }
                }
                OutlinedTextField(
                    value = custom,
                    onValueChange = { input -> custom = input.filter(Char::isDigit).take(maxMinutes.toString().length) },
                    label = { Text(stringResource(R.string.sleep_custom_label, maxMinutes)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { startCustom() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (timerActive) {
                    TextButton(onClick = onTurnOff) { Text(stringResource(R.string.sleep_turn_off)) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = ::startCustom, enabled = customMinutes != null) {
                Text(stringResource(R.string.sleep_start))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}
