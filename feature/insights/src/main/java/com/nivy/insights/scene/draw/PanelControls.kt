package com.nivy.insights.scene.draw

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.nivy.design.system.haptics.stopPassed
import com.nivy.design.system.motion.SwapInPlace
import com.nivy.insights.scene.ScenePart
import com.nivy.insights.scene.all
import com.nivy.wallet.ui.component.EndsLine
import com.nivy.wallet.ui.component.wholeAmount
import com.nivy.wallet.ui.theme.components.NivySlider
import com.nivy.wallet.ui.theme.components.SegmentedTrack
import com.nivy.wallet.utils.AmountPrivacy
import kotlin.math.roundToInt

// What a person sets on a panel. Where each is comes from the scene alone: a change is told, and shows once it
// comes back.

/**
 * An amount the person can try others of, its name and what it's at over a slider that goes from its first stop to
 * its last: [onSet] gets its path and each stop it comes to, with a tick of the phone's.
 */
@Composable
internal fun AmountSlider(slider: ScenePart.Slider, onSet: (path: String, value: Double) -> Unit) {
    val stops = remember(slider.stops) { slider.stops.all }
    val haptics = LocalHapticFeedback.current
    val value = slider.value.value
    // It goes by stops, not by amounts: from 0 to the last. An answer may open it between two of them.
    val position = ((value - slider.stops.least) / slider.stops.step).toFloat()
    Column(Modifier.padding(horizontal = 8.dp)) {
        EndsLine(
            start = { RowName(slider.label) },
            end = { RowAmount(slider.value.written, weight = FontWeight.Bold) },
        )
        NivySlider(
            name = slider.label,
            state = slider.value.written,
            position = position.coerceIn(0f, stops.lastIndex.toFloat()),
            range = 0f..stops.lastIndex.toFloat(),
            least = endOf(stops.first()),
            most = endOf(stops.last()),
            onPosition = { to ->
                val stop = stops[to.roundToInt()]
                if (stop != value) {
                    haptics.stopPassed()
                    onSet(slider.path, stop)
                }
            },
            // Those between the two ends.
            steps = stops.size - 2,
            track = MaterialTheme.colorScheme.surface,
        )
    }
}

// What a slider's end stands for, whole as its stops are; nothing while the app hides amounts.
private fun endOf(stop: Double): String = if (AmountPrivacy.hidden) "" else wholeAmount(stop)

/**
 * Two or three views of the same figures, a tap away from each other: [onSet] gets the choice's path and the place
 * of the view that's tapped. The one that shows fades into the next, in place. The views' names are side by side,
 * or one under the other where a word of one doesn't fit beside the others.
 */
@Composable
internal fun ViewChoice(choice: ScenePart.Choice, currency: String, onSet: (path: String, value: Double) -> Unit) {
    val labels = choice.options.map { it.label }
    val style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.ExtraBold)
    val measurer = rememberTextMeasurer()
    val gap = with(LocalDensity.current) { TrackGap.roundToPx() }
    Column {
        BoxWithConstraints {
            val option = (constraints.maxWidth - gap * (labels.size + 1)) / labels.size
            val stacked = remember(labels, option, style) { labels.any { measurer.widestWord(it, style) > option } }
            SegmentedTrack(
                labels = labels,
                selected = choice.shown,
                track = MaterialTheme.colorScheme.surface,
                stacked = stacked,
            ) { view -> onSet(choice.path, view.toDouble()) }
        }
        Spacer(Modifier.height(16.dp))
        SwapInPlace(
            target = choice.shown to choice.options[choice.shown].part,
            contentKey = { (shown, _) -> shown },
        ) { (_, part) -> Part(part, currency, onSet) }
    }
}

// What a segmented track keeps free beside each of its options.
private val TrackGap = 8.dp
