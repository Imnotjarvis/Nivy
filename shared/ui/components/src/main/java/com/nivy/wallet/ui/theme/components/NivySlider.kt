package com.nivy.wallet.ui.theme.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.wallet.ui.component.EndsLine

/**
 * The app's one slider: a round thumb on a thin track, in the accent up to the thumb, over what its
 * ends stand for, [least] and [most]. What it's set to is said in words over it, by the dialog or
 * the panel it's in; TalkBack reads [name] and those words, [state], rather than how far along its
 * track it is. With [steps], it stops at that many places between its ends, and the thumb glides from
 * one to the next, as it does to where a tap puts it; without, a drag has it under the finger. The rest
 * of the track is [track]: the panels' color, or on a panel the page's.
 */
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
    // It goes where the thumb is on its way to a stop, not from stop to stop.
    val slider = remember(steps, range) { SliderState(position, steps, range).apply { shouldAutoSnap = false } }
    // Where the thumb is stays the caller's to say: the slider reports each move, and shows what
    // comes back.
    val thumb by animateFloatAsState(
        targetValue = position,
        animationSpec = if (steps == 0 && slider.isDragging) snap() else ThumbGlide,
        visibilityThreshold = (range.endInclusive - range.start) * Settled,
        label = "thumb",
    )
    slider.value = thumb
    Column(modifier) {
        Slider(
            state = slider,
            // Reported once: as the thumb is on its way to a stop, each touch has it go there again.
            onValueChange = { if (it != position) onPosition(it) },
            modifier = Modifier.semantics {
                contentDescription = name
                stateDescription = state
            },
            colors = colors,
            interactionSource = interactionSource,
            // Round under a finger too, where Material's narrows to a line.
            thumb = { Box(Modifier.size(ThumbSize).background(Nivy, CircleShape)) },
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

private val ThumbSize = 20.dp
private val TrackHeight = 4.dp

// How the thumb glides: a spring, which keeps its speed where it's sent further on the way, and how near
// its place, of the whole track, it's there.
private val ThumbGlide = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 1400f)
private const val Settled = 0.001f
