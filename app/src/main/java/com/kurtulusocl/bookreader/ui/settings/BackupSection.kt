package com.kurtulusocl.bookreader.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import com.kurtulusocl.bookreader.R
import com.kurtulusocl.bookreader.backup.BackupManager
import com.kurtulusocl.bookreader.ui.theme.Sizes
import com.kurtulusocl.bookreader.ui.theme.Spacing

/**
 * Creating a backup and restoring one. Both go through the system's file picker, so the user decides where the file
 * lives (the phone, an SD card, Google Drive...). A restore asks first, because it replaces settings.
 */
@Composable
fun BackupSection(manager: BackupManager) {
    val scope = rememberCoroutineScope()
    val controller = remember(manager, scope) { BackupController(manager, scope) }
    val state = controller.state
    val working = state is BackupState.Working
    var confirmRestore by rememberSaveable { mutableStateOf(false) }

    val createLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(stringResource(R.string.backup_mime_type)),
        onResult = controller::export,
    )
    val openLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = controller::restore,
    )
    val restoreMimeTypes = stringArrayResource(R.array.backup_open_mime_types)

    Text(
        text = stringResource(R.string.backup_message),
        style = MaterialTheme.typography.bodyMedium,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Small)) {
        OutlinedButton(
            onClick = { createLauncher.launch(controller.suggestedFileName()) },
            enabled = !working,
        ) {
            Text(stringResource(R.string.backup_export))
        }
        OutlinedButton(onClick = { confirmRestore = true }, enabled = !working) {
            Text(stringResource(R.string.backup_restore))
        }
    }
    when (state) {
        BackupState.Idle -> Unit
        BackupState.Working -> Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(Sizes.Spinner))
            Text(stringResource(R.string.backup_working))
        }
        is BackupState.Saved -> Text(
            text = stringResource(R.string.backup_saved, state.summary.books, state.summary.bookmarks),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        is BackupState.Restored -> Text(
            text = if (state.summary.waiting == 0) {
                stringResource(R.string.backup_restored, state.summary.matched)
            } else {
                stringResource(R.string.backup_restored_waiting, state.summary.matched, state.summary.waiting)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        is BackupState.Failed -> Text(
            text = stringResource(state.messageRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text(stringResource(R.string.backup_restore_confirm_title)) },
            text = { Text(stringResource(R.string.backup_restore_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRestore = false
                        openLauncher.launch(restoreMimeTypes)
                    },
                ) { Text(stringResource(R.string.action_continue)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestore = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
