package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.wallet.ui.component.EndsLine

/**
 * The app's one slider: a round thumb on a thin track, in the accent up to the thumb, over what its
 * ends stand for, [least] and [most]. What it's set to is said in words over it, by the dialog or
 * the panel it's in; TalkBack reads [name] and those words, [state], rather than how far along its
 * track it is. With [steps], it stops at that many places between its ends. The rest of the track is
 * [track]: the panels' color, or on a panel the page's.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NivySlider(
    name: String,
    state: String,
    position: Float,
    range: ClosedFloatingPointRange<Float>,
    least: String,
    most: String,
    onPosition: (Float) -> Unit,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    track: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val colors = SliderDefaults.colors(
        thumbColor = Nivy,
        activeTrackColor = Nivy,
        inactiveTrackColor = track,
    )
    // Where the thumb is stays the caller's to say: the slider reports each move, and shows what
    // comes back.
    val slider = remember(steps, range) { SliderState(position, steps, range) }
    slider.value = position
    Column(modifier) {
        Slider(
            state = slider,
            onValueChange = onPosition,
            modifier = Modifier.semantics {
                contentDescription = name
                stateDescription = state
            },
            colors = colors,
            interactionSource = interactionSource,
            thumb = {
                SliderDefaults.Thumb(interactionSource = interactionSource, colors = colors, thumbSize = ThumbSize)
            },
            track = { sliderState ->
                SliderDefaults.Track(
                    sliderState = sliderState,
                    modifier = Modifier.height(TrackHeight),
                    colors = colors,
                    drawStopIndicator = null,
                    drawTick = { _, _ -> },
                    thumbTrackGapSize = 0.dp,
                )
            },
        )
        val style = MaterialTheme.typography.labelSmall.copy(color = Gray)
        EndsLine(start = { Text(text = least, style = style) }, end = { Text(text = most, style = style) })
    }
}

private val ThumbSize = DpSize(20.dp, 20.dp)
private val TrackHeight = 4.dp
