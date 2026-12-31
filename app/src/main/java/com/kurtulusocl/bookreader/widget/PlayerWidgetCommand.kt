package com.kurtulusocl.bookreader.widget

/** The buttons of the widget that act on the playback. Each is sent as a broadcast with [action]. */
enum class PlayerWidgetCommand(val action: String) {
    PREVIOUS("com.kurtulusocl.bookreader.widget.action.PREVIOUS"),
    PLAY_PAUSE("com.kurtulusocl.bookreader.widget.action.PLAY_PAUSE"),
    NEXT("com.kurtulusocl.bookreader.widget.action.NEXT"),
    ;

    companion object {
        /** The command a broadcast with this action asks for; null for any other action. */
        fun fromAction(action: String?): PlayerWidgetCommand? = entries.firstOrNull { it.action == action }
    }
}
