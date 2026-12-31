package com.kurtulusocl.bookreader.ui.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.stringResource
import com.kurtulusocl.bookreader.R

private const val PERCENT = 100f

/**
 * Slider for the reading speed. The limits and the step come from config.xml. The new speed is
 * applied when the finger is lifted, so reading is not restarted at every step of the drag.
 */
@Composable
fun SpeedControl(
    rate: Float,
    onRateChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val minPercent = integerResource(R.integer.speech_rate_min_percent)
    val maxPercent = integerResource(R.integer.speech_rate_max_percent)
    val stepPercent = integerResource(R.integer.speech_rate_step_percent)
    var sliderPercent by remember(rate) { mutableFloatStateOf(rate * PERCENT) }

    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.speed_label, sliderPercent / PERCENT),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = sliderPercent,
            onValueChange = { sliderPercent = it },
            onValueChangeFinished = { onRateChange(sliderPercent / PERCENT) },
            valueRange = minPercent.toFloat()..maxPercent.toFloat(),
            steps = (maxPercent - minPercent) / stepPercent - 1,
        )
    }
}
