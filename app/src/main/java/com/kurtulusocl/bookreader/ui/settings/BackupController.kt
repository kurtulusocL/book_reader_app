package com.kurtulusocl.bookreader.ui.settings

import android.database.sqlite.SQLiteException
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kurtulusocl.bookreader.R
import com.kurtulusocl.bookreader.backup.BackupException
import com.kurtulusocl.bookreader.backup.BackupManager
import com.kurtulusocl.bookreader.backup.BackupSummary
import com.kurtulusocl.bookreader.backup.RestoreSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What the backup section of the settings shows. */
sealed interface BackupState {

    data object Idle : BackupState

    data object Working : BackupState

    data class Saved(val summary: BackupSummary) : BackupState

    data class Restored(val summary: RestoreSummary) : BackupState

    data class Failed(@StringRes val messageRes: Int) : BackupState
}

/** Creates and restores backups for the settings screen. */
class BackupController(
    private val manager: BackupManager,
    private val scope: CoroutineScope,
) {

    var state: BackupState by mutableStateOf(BackupState.Idle)
        private set

    /** The name suggested for a new backup file. */
    fun suggestedFileName(): String = manager.suggestedFileName()

    /** Writes a backup into the file the user picked; nothing happens when the user picked none. */
    fun export(uri: Uri?) {
        if (uri != null) run { BackupState.Saved(manager.export(uri)) }
    }

    /** Restores from the file the user picked; nothing happens when the user picked none. */
    fun restore(uri: Uri?) {
        if (uri != null) run { BackupState.Restored(manager.restore(uri)) }
    }

    private fun run(work: suspend () -> BackupState) {
        if (state is BackupState.Working) return
        state = BackupState.Working
        scope.launch {
            state = try {
                work()
            } catch (error: BackupException) {
                BackupState.Failed(messageFor(error.reason))
            } catch (error: SQLiteException) {
                BackupState.Failed(R.string.backup_error_failed)
            }
        }
    }

    @StringRes
    private fun messageFor(reason: BackupException.Reason): Int = when (reason) {
        BackupException.Reason.WRITE_FAILED -> R.string.backup_error_write
        BackupException.Reason.READ_FAILED -> R.string.backup_error_read
        BackupException.Reason.NOT_A_BACKUP -> R.string.backup_error_not_a_backup
        BackupException.Reason.TOO_NEW -> R.string.backup_error_too_new
    }
}
