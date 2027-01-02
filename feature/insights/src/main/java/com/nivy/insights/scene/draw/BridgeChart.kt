package com.nivy.insights.scene.draw

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.insights.scene.ScenePart.Bridge
import com.nivy.ui.R
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.EndsLine
import com.nivy.wallet.ui.component.widestWord
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.formatAlways
import kotlin.math.abs

/**
 * What took an amount from what it was to what it is: a step for each change, each starting where the one before
 * it ended, to the whole difference at the end, in the text's color, the one the answer is about in the accent.
 * The steps start at what it was, which is said under them, so that a change that's small beside the whole can
 * still be told apart. Where a name or an amount has no room over its step, they go along rows. While the app
 * hides amounts, the chart leaves them out and keeps their room.
 */
@Composable
internal fun BridgeChart(bridge: Bridge, currency: String) {
    val steps = remember(bridge) { bridge.steps() }
    Column {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val measurer = rememberTextMeasurer()
            val style = MaterialTheme.typography.labelSmall
            val slot = constraints.maxWidth / steps.size - with(LocalDensity.current) { (NameRoom * 2).roundToPx() }
            val fit = remember(steps, currency, slot, style) { measurer.fits(steps, currency, style, slot) }
            if (fit) StepColumns(steps, currency, bridge.said(steps, currency)) else StepRows(steps, currency)
        }
        Spacer(Modifier.height(12.dp))
        ContextNote(stringResource(R.string.insights_steps_start_from, bridge.from.label, bridge.from.value.written))
    }
}

/**
 * A step of a bridge: what it's of, its [label], and where it goes [from] and [to], what the amount was being 0.
 * It's [strong], in the text's color, for the whole difference, or [picked], in the accent.
 */
internal class Step(
    val label: String,
    val from: Double,
    val to: Double,
    val picked: Boolean = false,
    val strong: Boolean = false,
) {
    val change: Double get() = to - from
}

/** A step for each change, from where the one before it ended, then one for the whole difference. */
internal fun Bridge.steps(): List<Step> {
    val levels = changes.runningFold(0.0) { level, change -> level + change.value.value }
    return changes.mapIndexed { index, change ->
        Step(change.label, from = levels[index], to = levels[index + 1], picked = change.picked)
    } + Step(to.label, from = 0.0, to = to.value.value - from.value.value, strong = true)
}

// The steps' highest place and their lowest, with where they start, 0, between the two.
private val List<Step>.high: Double get() = maxOf { maxOf(it.from, it.to) }.coerceAtLeast(0.0)
private val List<Step>.low: Double get() = minOf { minOf(it.from, it.to) }.coerceAtMost(0.0)

// Whether every word of the names, and every change, fits a step [slot] pixels wide.
private fun TextMeasurer.fits(steps: List<Step>, currency: String, style: TextStyle, slot: Int): Boolean {
    val widest = style.copy(fontWeight = FontWeight.ExtraBold)
    return steps.all { step ->
        maxOf(widestWord(step.label, widest), widestWord(step.inFull(currency), widest)) <= slot
    }
}

// What a step changes, over its bar: "+144.00", in full also while the app hides amounts, as its room stays.
private fun Step.inFull(currency: String): String = signOf(change) + abs(change).formatAlways(currency)

@Composable
@ReadOnlyComposable
private fun Step.color(): Color = when {
    picked -> Nivy
    strong -> MaterialTheme.colorScheme.onSurface
    else -> Gray
}

private fun Step.style(base: TextStyle): TextStyle =
    base.copy(fontWeight = if (picked || strong) FontWeight.ExtraBold else FontWeight.Normal)

@Composable
private fun StepColumns(steps: List<Step>, currency: String, said: String) {
    val ink = MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.labelSmall
    Column(Modifier.clearAndSetSemantics { contentDescription = said }) {
        StepBars(steps, currency)
        Spacer(Modifier.height(8.dp))
        Row {
            steps.forEach { step ->
                Text(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = NameRoom),
                    text = step.label,
                    textAlign = TextAlign.Center,
                    style = step.style(style).copy(color = if (step.picked || step.strong) ink else Gray),
                )
            }
        }
    }
}

@Composable
private fun StepBars(steps: List<Step>, currency: String) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val hidden = AmountPrivacy.hidden
    val colors = steps.map { it.color() }
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface)
    val styles = steps.map { it.style(style) }
    val changes = remember(steps, currency, styles, density) {
        steps.zip(styles) { step, own -> measurer.measure(step.inFull(currency), own, softWrap = false) }
    }
    val line = Gray
    Canvas(Modifier.fillMaxWidth().height(176.dp)) {
        val over = 4.dp.toPx()
        val top = changes.maxOf { it.size.height } + over
        val (high, low) = steps.high to steps.low
        fun y(value: Double) = top + ((high - value) / (high - low)).toFloat() * (size.height - top)
        val slot = size.width / steps.size
        val bar = slot * BarShare
        steps.forEachIndexed { index, step ->
            val left = index * slot + (slot - bar) / 2
            val upper = y(maxOf(step.from, step.to))
            val lower = y(minOf(step.from, step.to))
            if (index < steps.lastIndex) {
                // On to where the next one starts.
                drawLine(line, Offset(left, y(step.to)), Offset(left + slot, y(step.to)), 1.dp.toPx())
            }
            drawRoundRect(
                color = colors[index],
                topLeft = Offset(left, upper),
                size = Size(bar, maxOf(lower - upper, LeastStep.toPx())),
                cornerRadius = CornerRadius(4.dp.toPx()),
            )
            val change = changes[index]
            if (!hidden) {
                val across = left + (bar - change.size.width) / 2
                drawText(change, topLeft = Offset(across, upper - change.size.height - over))
            }
        }
        drawLine(line, Offset(0f, y(0.0)), Offset(size.width, y(0.0)), 1.dp.toPx())
    }
}

@Composable
private fun StepRows(steps: List<Step>, currency: String) {
    val (high, low) = steps.high to steps.low
    Column(Modifier.padding(horizontal = 8.dp)) {
        steps.forEachIndexed { index, step ->
            val color = step.color()
            if (index > 0) Spacer(Modifier.height(12.dp))
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                EndsLine(
                    start = { RowName(step.label, picked = step.picked) },
                    end = { RowAmount(shownChange(step.change, currency)) },
                )
                Spacer(Modifier.height(4.dp))
                Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                    fun x(value: Double) = ((value - low) / (high - low)).toFloat() * size.width
                    val start = x(minOf(step.from, step.to))
                    val wide = maxOf(x(maxOf(step.from, step.to)) - start, LeastStep.toPx())
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(minOf(start, size.width - wide), 0f),
                        size = Size(wide, size.height),
                        cornerRadius = CornerRadius(3.dp.toPx()),
                    )
                }
            }
        }
    }
}

// What TalkBack reads: what it was, each change, and what it is, with the whole difference.
private fun Bridge.said(steps: List<Step>, currency: String): String = buildList {
    add("${from.label} ${from.value.written}")
    steps.dropLast(1).forEach { add("${it.label} ${shownChange(it.change, currency)}") }
    add("${to.label} ${to.value.written}")
    add(shownChange(steps.last().change, currency))
}.joinToString()

// A step's bar, of the room it has across, and the room at either side of its name.
private const val BarShare = 0.72f
private val NameRoom = 2.dp

// What a change too small to be seen is still drawn as.
private val LeastStep = 3.dp
