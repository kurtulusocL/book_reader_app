package com.kurtulusocl.bookreader.ui.library

import androidx.annotation.StringRes

/** Progress of adding a PDF to the library. */
sealed interface ImportState {

    data object Idle : ImportState

    data object Importing : ImportState

    data class Failed(@StringRes val messageRes: Int) : ImportState
}
