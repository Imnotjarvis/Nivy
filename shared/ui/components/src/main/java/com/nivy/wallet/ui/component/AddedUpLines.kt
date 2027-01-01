package com.nivy.wallet.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.format
import java.time.LocalDate

/** A line of [AddedUpLines]: the money of one [kind] it adds up, its [values], and its [color]. */
@Immutable
data class AddedUpLine(val values: List<Double>, val color: Color, val kind: AmountKind = AmountKind.Mixed)

/**
 * A period's money added up a point at a time, on a chart of [count] points: the [lines], each in
 * its color, to the point the period got to, ending in a ringed one; the period [before]'s, grey
 * and thinner under them, a smaller point where it was by then, or where it's [comparedAt]. With the
 * [ahead] bands, one a point from the one the period got to, where the first line is likely heading is
 * drawn too ([likelyAhead]). With a [currency], each end is labeled with what it came to, the highest
 * over it, the others under theirs. While amounts are hidden the labels are left out, their room kept,
 * so the lines stay as they were; one hidden beside one that shows is left out whole
 * ([AmountPrivacy.hidesBeside]).
 */
@Composable
fun AddedUpLines(
    count: Int,
    lines: List<AddedUpLine>,
    currency: String?,
    modifier: Modifier = Modifier,
    before: List<Double>? = null,
    comparedAt: Int? = lines.first().values.lastIndex,
    ahead: List<Band>? = null,
) {
    val shown = lines.filterNot { line -> lines.any { AmountPrivacy.hidesBeside(line.kind, it.kind) } }
    val ring = MaterialTheme.colorScheme.surfaceVariant
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.ExtraBold,
    )
    val ends = currency?.takeUnless { shown.any { AmountPrivacy.hides(it.kind) } }?.let {
        shown.map { measurer.measure(it.values.last().format(currency, it.kind), style) }
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(if (currency != null) LabeledHeight else LinesHeight)
            .testTag("added_up_lines")
    ) {
        if (count < 2) return@Canvas
        val highest = shown.map { it.values.last() } + listOfNotNull(before?.lastOrNull(), ahead?.lastOrNull()?.high)
        val max = highest.max().takeIf { it > 0 }?.times(LinesHeadroom) ?: 1.0
        val top = if (currency != null) LabelSpace.toPx() else ChartPointRing.toPx()
        val bottom = size.height - ChartPointRing.toPx()
        fun x(index: Int) = index / (count - 1f) * size.width
        fun y(value: Double) = bottom - (value / max).toFloat() * (bottom - top)
        fun points(values: List<Double>) = values.indices.map { Offset(x(it), y(values[it])) }
        if (before != null) chartLine(points(before), Gray, BeforeWidth)
        fun smallPoint(at: Offset, color: Color) = pointInRing(at, color, ring, SmallPoint, SmallRing)
        if (ahead != null && ahead.size > 1) {
            val (values, color) = shown.first()
            val likely = likelyAhead(ahead, color) { index, amount -> Offset(x(values.lastIndex + index), y(amount)) }
            smallPoint(likely.last(), color)
        }
        shown.forEach { chartLine(points(it.values), it.color) }
        if (comparedAt != null) before?.getOrNull(comparedAt)?.let { smallPoint(Offset(x(comparedAt), y(it)), Gray) }
        fun end(values: List<Double>) = Offset(x(values.lastIndex), y(values.last()))
        shown.forEach { pointInRing(end(it.values), it.color, ring) }
        if (ends == null) return@Canvas
        // Each end's amount, the highest over it, the others under theirs, apart and off the lines.
        val highestLine = shown.indices.maxBy { shown[it].values.last() }
        val labels = shown.mapIndexed { index, line ->
            ChartLabel(
                end(line.values),
                ends[index].size.width.toFloat(),
                ends[index].size.height.toFloat(),
                above = index == highestLine,
                gapAbove = EndGap.toPx(),
                gapBelow = EndBelowGap.toPx(),
            )
        }
        val drawn = listOfNotNull(before?.let(::points)) + shown.map { points(it.values) }
        placeLabels(labels, drawn, labelRoom()).forEachIndexed { index, placed -> drawLabel(ends[index], placed, ring) }
    }
}

/**
 * The labels under [AddedUpLines]' chart of [count] points: the first of the period's [points], a
 * [step] apart, the one at [reached] unless it's near either end, and the last.
 */
@Composable
@ReadOnlyComposable
fun addedUpAxis(
    points: List<LocalDate>,
    step: ChartStep,
    reached: Int,
    count: Int = points.size,
): List<Pair<Float, String>> {
    if (count < 2) return emptyList()
    val at = reached / (count - 1f)
    return listOfNotNull(
        0f to addedUpLabel(points.first(), points, step),
        (at to addedUpLabel(points[reached], points, step)).takeIf {
            reached < points.lastIndex && at > EdgeRoom && at < 1 - EdgeRoom
        },
        points.lastIndex / (count - 1f) to addedUpLabel(points.last(), points, step),
    )
}

// A point's day: its number in a calendar month, else as the stats screens label a point.
@Composable
@ReadOnlyComposable
private fun addedUpLabel(day: LocalDate, points: List<LocalDate>, step: ChartStep): String {
    val first = points.first()
    val last = points.last()
    return if (step == ChartStep.Day && first.dayOfMonth == 1 && first.month == last.month) {
        "${day.dayOfMonth}"
    } else {
        pointLabel(day, step, spansYears = first.year != last.year)
    }
}

private const val LinesHeadroom = 1.1
private const val EdgeRoom = 0.12f
private val LinesHeight = 110.dp
private val LabeledHeight = 136.dp
private val LabelSpace = 28.dp
private val EndGap = 8.dp
private val EndBelowGap = 10.dp
private val BeforeWidth = 2.5.dp
private val SmallPoint = 3.5.dp
private val SmallRing = 6.dp
