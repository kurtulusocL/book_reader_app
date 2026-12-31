package com.kurtulusocl.bookreader.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Tells one, two and three quick presses of a headset button apart.
 *
 * Presses that follow each other within the window ([windowMs]) belong together. The group is reported when the window runs out
 * without another press, or at once on the third press, since there is nothing beyond it.
 *
 * @param scope runs the wait; it must run on the thread the callbacks are meant for.
 * @param windowMs gives the longest time between two presses of one group in milliseconds. It is asked at every press,
 * so a change the user makes in the settings counts from the next press on.
 */
class HeadsetButtonDetector(
    private val scope: CoroutineScope,
    private val windowMs: () -> Long,
    private val onSinglePress: () -> Unit,
    private val onDoublePress: () -> Unit,
    private val onTriplePress: () -> Unit,
) {

    private var presses = 0
    private var pending: Job? = null

    /** Call once for every press of the button. */
    fun onPress() {
        pending?.cancel()
        presses++
        if (presses >= MAX_PRESSES) {
            report()
        } else {
            pending = scope.launch {
                delay(windowMs())
                report()
            }
        }
    }

    private fun report() {
        val count = presses
        presses = 0
        pending = null
        when (count) {
            1 -> onSinglePress()
            2 -> onDoublePress()
            else -> onTriplePress()
        }
    }

    private companion object {
        /** The longest group that means something: single, double and triple press. */
        const val MAX_PRESSES = 3
    }
}
