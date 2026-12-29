package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * The labels under a chart of [count] months, [axis]: a name or an initial a month, the [selected] one's
 * marked, or each one's initial where the names have no room, as in larger text. Of the years over more
 * months, of the names with none selected, and of the initials, only those with room are shown. So no two
 * touch.
 */
@Composable
fun MonthLabels(axis: List<Pair<Float, String>>, count: Int, selected: Int?, modifier: Modifier = Modifier) {
    val named = axis.size == count
    if (named && selected != null) {
        NamesOrInitials(axis, selected, modifier)
    } else {
        LabelsWithRoom(axis, modifier, gap = if (named) NamesGap else LabelsGap)
    }
}

@Composable
private fun NamesOrInitials(names: List<Pair<Float, String>>, selected: Int, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold)
    val widest = names.maxOf { (_, name) -> measurer.measure(name, style).size.width }
    val gap = with(LocalDensity.current) { NamesGap.roundToPx() }
    BoxWithConstraints(modifier) {
        if ((widest + gap) * names.size <= constraints.maxWidth) {
            AxisLabels(names, selectedIndex = selected)
        } else {
            LabelsWithin(constraints.maxWidth, names.map { (at, name) -> at to name.take(1) }, NamesGap, selected)
        }
    }
}

/**
 * The [labels] under a chart, each at its place across it, the [selected] one, if any, marked: every one or,
 * where they don't all have room, a [gap] between them, as in large text or over many years, every other one,
 * or fewer ([withRoom]), never without the [selected] one.
 */
@Composable
fun LabelsWithRoom(
    labels: List<Pair<Float, String>>,
    modifier: Modifier = Modifier,
    gap: TextUnit = LabelsGap,
    selected: Int? = null,
) {
    BoxWithConstraints(modifier) { LabelsWithin(constraints.maxWidth, labels, gap, selected) }
}

// Those of [labels] with room in a chart [width] wide, the [selected] one, if any, marked, and never left out.
@Composable
private fun LabelsWithin(width: Int, labels: List<Pair<Float, String>>, gap: TextUnit, selected: Int? = null) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal)
    val widths = labels.map { (_, text) -> measurer.measure(text, style).size.width }
    val room = with(LocalDensity.current) { gap.roundToPx() }
    val shown = withRoom(labels.map { it.first }, widths, width, room, kept = selected ?: labels.lastIndex)
    AxisLabels(labels.slice(shown), selectedIndex = shown.indexOf(selected).takeIf { it >= 0 })
}

/**
 * Which labels under a chart [width] wide to show, by index: the [kept] one, the last unless another is
 * picked, and from it every one, every other one, every third, and so on, the most that have room, a [gap]
 * apart or more. The first is left out on its own where only it has no room, as a first month's beside a
 * January near it. Each is centered on its one of [places] across the chart, from 0 to 1, as wide as its
 * one of [widths], and kept inside the chart, as [AxisLabels] draws it.
 */
internal fun withRoom(
    places: List<Float>,
    widths: List<Int>,
    width: Int,
    gap: Int,
    kept: Int = places.lastIndex,
): List<Int> {
    val lefts = places.zip(widths) { place, label ->
        (place * width - label / 2f).coerceIn(0f, (width - label).coerceAtLeast(0).toFloat())
    }
    return (1..places.size).asSequence()
        .map { every -> places.indices.filter { (it - kept) % every == 0 } }
        .flatMap { shown -> sequenceOf(shown, shown - 0) }
        .filter { shown -> kept in shown }
        .firstOrNull { shown ->
            shown.zipWithNext().all { (one, next) -> lefts[one] + widths[one] + gap <= lefts[next] }
        }
        .orEmpty()
}

// The least between two labels side by side, in the text's own unit, so that it grows with it: more than
// the space inside one, as in "Jan 2026"; and less between the months' short names, which read apart as
// near as they are on a narrow phone.
private val LabelsGap = 8.sp
private val NamesGap = 2.sp
