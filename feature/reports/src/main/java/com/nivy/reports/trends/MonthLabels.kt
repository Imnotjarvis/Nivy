package com.nivy.reports.trends

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.nivy.wallet.ui.component.AxisLabels

/**
 * The labels under a chart of [count] months, as [monthAxis] has them, [axis]: a name a month, the
 * [selected] one's marked, or each one's initial where the names have no room, as in larger text. Of the
 * years over more months, and of the names with none selected, only those with room are shown. So no two
 * touch.
 */
@Composable
internal fun MonthLabels(axis: List<Pair<Float, String>>, count: Int, selected: Int? = null) {
    val named = axis.size == count
    if (named && selected != null) {
        NamesOrInitials(axis, selected)
    } else {
        LabelsWithRoom(axis, gap = if (named) NamesGap else LabelsGap)
    }
}

@Composable
private fun NamesOrInitials(names: List<Pair<Float, String>>, selected: Int) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold)
    val widest = names.maxOf { (_, name) -> measurer.measure(name, style).size.width }
    val gap = with(LocalDensity.current) { NamesGap.roundToPx() }
    BoxWithConstraints {
        val fit = (widest + gap) * names.size <= constraints.maxWidth
        AxisLabels(if (fit) names else names.map { (at, name) -> at to name.take(1) }, selectedIndex = selected)
    }
}

/**
 * The [labels] under a chart, each at its place across it: every one or, where they don't all have room,
 * a [gap] between them, as in large text or over many years, every other one, or fewer ([withRoom]).
 */
@Composable
internal fun LabelsWithRoom(labels: List<Pair<Float, String>>, gap: TextUnit = LabelsGap) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal)
    val widths = labels.map { (_, text) -> measurer.measure(text, style).size.width }
    val room = with(LocalDensity.current) { gap.roundToPx() }
    BoxWithConstraints {
        AxisLabels(labels.slice(withRoom(labels.map { it.first }, widths, constraints.maxWidth, room)))
    }
}

/**
 * Which labels under a chart [width] wide to show, by index: the last, and before it every one, every
 * other one, every third, and so on, the most that have room, a [gap] apart or more. The first is left
 * out on its own where only it has no room, as a first month's beside a January near it. Each is
 * centered on its one of [places] across the chart, from 0 to 1, as wide as its one of [widths], and
 * kept inside the chart, as [AxisLabels] draws it.
 */
internal fun withRoom(places: List<Float>, widths: List<Int>, width: Int, gap: Int): List<Int> {
    val lefts = places.zip(widths) { place, label ->
        (place * width - label / 2f).coerceIn(0f, (width - label).coerceAtLeast(0).toFloat())
    }
    return (1..places.size).asSequence()
        .map { every -> (places.lastIndex downTo 0 step every).reversed().toList() }
        .flatMap { shown -> sequenceOf(shown, shown - 0) }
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
