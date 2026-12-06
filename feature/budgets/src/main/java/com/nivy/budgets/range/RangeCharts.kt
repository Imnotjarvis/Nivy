package com.nivy.budgets.range

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.budgets.buckets.Bucket
import com.nivy.budgets.buckets.bucketColor
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.BarLabel
import com.nivy.wallet.ui.component.barLabels
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.pointLabel
import java.time.LocalDate

// A range's bar charts: a bar a part, labelled under it by month or year, lighter where it isn't whole.

/** The labels under a range's bars, and which of them, if any, is the part still running. */
internal class PartLabels(val labels: List<Pair<Float, String>>, val running: Int?)

@Composable
@ReadOnlyComposable
internal fun partLabels(range: BudgetRange): PartLabels {
    val startDay = LocalPeriodState.current.startDayOfMonth
    val points = range.parts.map { partPoint(it, range.step, startDay) }
    val running = range.parts.indexOfFirst { it.elapsed > 0 && it.elapsed < it.months }
    val shown = barLabels(points, range.step)
    return PartLabels(
        labels = shown.map { (index, label) ->
            val point = points[index]
            (index + SlotMiddle) / points.size to when (label) {
                BarLabel.DayNumber -> "${point.dayOfMonth}"
                BarLabel.Date -> dayLabel(point)
                BarLabel.MonthName -> pointLabel(point, ChartStep.Month, spansYears = false)
                BarLabel.Year -> "${point.year}"
            }
        },
        running = shown.indexOfFirst { it.first == running }.takeIf { it >= 0 },
    )
}

@Composable
internal fun RangeAxisLabels(labels: PartLabels) {
    AxisLabels(labels.labels, Modifier.padding(horizontal = 8.dp), selectedIndex = labels.running)
}

/**
 * The first day of the month a [part] belongs to, as the months are counted from [startDayOfMonth]
 * (a day past a month's end is its last); of its year, when the parts are years.
 */
internal fun partPoint(part: RangePart, step: ChartStep, startDayOfMonth: Int): LocalDate {
    val day = part.first
    val month = if (day.dayOfMonth >= minOf(startDayOfMonth, day.lengthOfMonth())) day else day.minusMonths(1)
    return if (step == ChartStep.Year) LocalDate.of(month.year, 1, 1) else month.withDayOfMonth(1)
}

/** How high a range's bars may go, over the highest of the [amounts]: 1 when there's nothing to draw. */
internal fun barsTop(amounts: List<Double>): Double =
    amounts.maxOrNull()?.takeIf { it > 0 }?.times(BarsHeadroom) ?: 1.0

/** A bar a part: its salary as the track, the buckets stacked on it in the order they come out of it. */
@Composable
internal fun SalaryBars(parts: List<RangePart>) {
    val track = MaterialTheme.colorScheme.surface
    val buckets = Bucket.entries.map { bucketColor(it) }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(168.dp)
    ) {
        val stacks = parts.map { listOf(it.bills, it.investments, it.setAside, it.spent) }
        val top = barsTop(parts.indices.map { maxOf(parts[it].salary, stacks[it].sum()) })
        fun h(amount: Double) = (amount.coerceAtLeast(0.0) / top).toFloat() * size.height
        val gap = StackGap.toPx()
        eachBar(parts.size) { index, left, bar ->
            val radius = CornerRadius(minOf(bar / 2, SmallRadius.toPx()))
            val alpha = if (parts[index].whole) 1f else LighterAlpha
            val salary = h(parts[index].salary)
            drawRoundRect(track, Offset(left, size.height - salary), Size(bar, salary), radius)
            var bottom = size.height
            stacks[index].forEachIndexed { bucket, amount ->
                val height = h(amount)
                if (height > gap) {
                    drawRoundRect(
                        buckets[bucket].copy(alpha = alpha),
                        Offset(left, bottom - height + gap),
                        Size(bar, height - gap),
                        radius,
                    )
                }
                bottom -= height
            }
        }
        // Each part's salary, dashed across its slot: what's over it was spent beyond the salary.
        val slot = size.width / parts.size
        val line = Path()
        parts.forEachIndexed { index, part ->
            val y = size.height - h(part.salary)
            if (index == 0 || part.salary != parts[index - 1].salary) line.moveTo(index * slot, y)
            line.lineTo((index + 1) * slot, y)
        }
        drawPath(
            line,
            Gray,
            style = Stroke(
                width = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(Dash.toPx(), Dash.toPx())),
            ),
        )
    }
}

/**
 * A bar a part: what it had, its [tracks], as the track, and what it spent, its [fills], over it;
 * red past the track, marked where the track ends. Parts that aren't whole are lighter.
 */
@Composable
internal fun TrackBars(parts: List<RangePart>, tracks: List<Double>, fills: List<Double>, color: Color, height: Dp) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val track = MaterialTheme.colorScheme.surface
    val red = expenseRed(panel)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(height)
    ) {
        val top = barsTop(tracks + fills)
        fun h(amount: Double) = (amount.coerceAtLeast(0.0) / top).toFloat() * size.height
        eachBar(parts.size) { index, left, bar ->
            val radius = CornerRadius(minOf(bar / 2, BarRadius.toPx()))
            val over = fills[index] > tracks[index]
            val had = h(tracks[index])
            val spent = h(fills[index])
            drawRoundRect(track, Offset(left, size.height - had), Size(bar, had), radius)
            drawRoundRect(
                (if (over) red else color).copy(alpha = if (parts[index].whole) 1f else LighterAlpha),
                Offset(left, size.height - spent),
                Size(bar, spent),
                radius,
            )
            if (over && had > 0) {
                // Where the part's money ended.
                val y = size.height - had
                drawLine(panel, Offset(left, y), Offset(left + bar, y), strokeWidth = OverMark.toPx())
            }
        }
    }
}

/**
 * A bar a part of what the buckets hold at its end, from the range's first part on: what's invested,
 * what's set aside and what isn't spent, stacked from a baseline in that order, each in its bucket's
 * color; what isn't spent below zero hangs under the baseline in red. A part still to come keeps its
 * place, empty. Parts that aren't whole are lighter.
 */
@Composable
internal fun SoFarBars(parts: List<RangePart>, bars: List<SoFarBar?>) {
    val red = expenseRed(MaterialTheme.colorScheme.surfaceVariant)
    val colors = listOf(Bucket.Investments, Bucket.SetAside, Bucket.SpendingMoney).map { bucketColor(it) }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(168.dp)
    ) {
        val gap = StackGap.toPx()
        val least = gap + MinPart.toPx()
        val scale = soFarScale(bars, size.height, least)
        if (scale.baseline < size.height) {
            // Zero, in the gap between the bars and what hangs under them.
            val y = scale.baseline + gap / 2
            drawLine(Gray, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }
        eachBar(parts.size) { index, left, bar ->
            val totals = bars[index] ?: return@eachBar
            val alpha = if (parts[index].whole) 1f else LighterAlpha
            val radius = CornerRadius(minOf(bar / 2, SmallRadius.toPx()))
            val stacked = listOf(totals.invested, totals.setAside, totals.notSpent.coerceAtLeast(0.0))
            var bottom = scale.baseline
            stackHeights(stacked, scale.perAmount, least, room = scale.baseline).forEachIndexed { bucket, height ->
                if (height > 0) {
                    drawRoundRect(
                        colors[bucket].copy(alpha = alpha),
                        Offset(left, bottom - height + gap),
                        Size(bar, height - gap),
                        radius,
                    )
                }
                bottom -= height
            }
            val under = stackHeights(listOf(-totals.notSpent), scale.perAmount, least, size.height - scale.baseline)
                .single()
            if (under > 0) {
                drawRoundRect(
                    red.copy(alpha = alpha),
                    Offset(left, scale.baseline + gap),
                    Size(bar, under - gap),
                    radius,
                )
            }
        }
    }
}

/**
 * How the buckets so far stand on a chart: the [baseline], from the chart's top, and the pixels an
 * amount takes, [perAmount].
 */
internal data class SoFarScale(val baseline: Float, val perAmount: Float)

/**
 * The buckets so far on a chart [height] pixels tall: the baseline at the bottom while no bar went
 * below zero; otherwise as high as the deepest needs under it, and [least] high at least, the room a
 * part with something in it takes. The tallest bar reaches a little under the top.
 */
internal fun soFarScale(bars: List<SoFarBar?>, height: Float, least: Float): SoFarScale {
    val shown = bars.filterNotNull()
    val above = barsTop(shown.map { it.invested + it.setAside + it.notSpent.coerceAtLeast(0.0) })
    val below = shown.maxOfOrNull { -it.notSpent }?.takeIf { it > 0 }?.times(BarsHeadroom)
    val baseline = if (below == null) height else minOf((above / (above + below)).toFloat() * height, height - least)
    return SoFarScale(baseline, baseline / above.toFloat())
}

/**
 * The heights of a bar's stacked [amounts], at [perAmount] pixels an amount: [least] at least for one
 * with something in it, none for one without. What that lifts past the [room] there is comes off the
 * tallest.
 */
internal fun stackHeights(amounts: List<Double>, perAmount: Float, least: Float, room: Float): List<Float> {
    val heights = amounts.map { if (it > 0) maxOf(it.toFloat() * perAmount, least) else 0f }.toMutableList()
    val past = heights.sum() - room
    if (past > 0) {
        val tallest = heights.indices.maxBy { heights[it] }
        heights[tallest] = (heights[tallest] - past).coerceAtLeast(0f)
    }
    return heights
}

// Each of [count] bars, centered on its slot: half of it, and no wider than a bar reads well.
private inline fun DrawScope.eachBar(count: Int, draw: (index: Int, left: Float, width: Float) -> Unit) {
    val slot = size.width / count
    val bar = minOf(slot * BarFraction, MaxBar.toPx())
    repeat(count) { draw(it, it * slot + (slot - bar) / 2, bar) }
}

private const val SlotMiddle = 0.5f
private const val BarFraction = 0.5f
private const val BarsHeadroom = 1.08

// Parts not whole: cut by the period, still running or still to come.
private const val LighterAlpha = 0.45f
private val MaxBar = 28.dp
private val BarRadius = 6.dp
private val SmallRadius = 4.dp
private val StackGap = 2.dp

// A stacked part with something in it is a sliver at least.
private val MinPart = 2.dp
private val OverMark = 2.dp
private val Dash = 4.dp
