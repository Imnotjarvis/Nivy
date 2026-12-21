package com.nivy.budgets.range

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.nivy.budgets.buckets.Bucket
import com.nivy.budgets.buckets.bucketColor
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.data.monthOf
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.BarLabel
import com.nivy.wallet.ui.component.BarLook
import com.nivy.wallet.ui.component.BarsHeadroom
import com.nivy.wallet.ui.component.LooksLegend
import com.nivy.wallet.ui.component.TrackBars
import com.nivy.wallet.ui.component.barLabels
import com.nivy.wallet.ui.component.barsTop
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.eachBar
import com.nivy.wallet.ui.component.lookBar
import com.nivy.wallet.ui.component.pointLabel
import java.time.LocalDate

// A range's bar charts: a bar a part, labelled under it by month or year, light-filled or outlined
// where it isn't whole.

/** The labels under a range's bars, and which of them, if any, is the part still running. */
internal class PartLabels(val labels: List<Pair<Float, String>>, val running: Int?)

/** The labels under the bars of [times]: as many of their months or years as fit. */
@Composable
@ReadOnlyComposable
internal fun partLabels(times: RangeTimes): PartLabels {
    val points = times.parts.map { it.month.atDay(1) }
    val running = times.parts.indexOfFirst { it.running }
    val shown = barLabels(points, times.step)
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
    val month = monthOf(part.first, startDayOfMonth)
    return if (step == ChartStep.Year) LocalDate.of(month.year, 1, 1) else month.atDay(1)
}

/**
 * A bar a part of [times]: the buckets stacked in the order they come out of its salary, as each
 * part's look has them (see [BarLook]), under the salary's line, dashed across its slot.
 */
@Composable
internal fun SalaryBars(times: RangeTimes, bars: List<SalaryBar>) {
    val buckets = Bucket.entries.map { bucketColor(it) }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(168.dp)
    ) {
        val top = barsTop(bars.map { maxOf(it.salary, it.stack.sum()) })
        fun h(amount: Double) = (amount.coerceAtLeast(0.0) / top).toFloat() * size.height
        val gap = StackGap.toPx()
        eachBar(bars.size) { index, left, bar ->
            val look = times.parts[index].look
            val radius = minOf(bar / 2, SmallRadius.toPx())
            var bottom = size.height
            bars[index].stack.forEachIndexed { bucket, amount ->
                val height = h(amount)
                if (height > gap) {
                    val topLeft = Offset(left, bottom - height + gap)
                    lookBar(look, buckets[bucket], topLeft, Size(bar, height - gap), radius)
                }
                bottom -= height
            }
        }
        // Each part's salary, dashed across its slot: what's under it and not stacked wasn't spent,
        // what's over it was spent beyond the salary.
        val slot = size.width / bars.size
        val line = Path()
        bars.forEachIndexed { index, part ->
            val y = size.height - h(part.salary)
            if (index == 0 || part.salary != bars[index - 1].salary) line.moveTo(index * slot, y)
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

/** What a range's spending money bars draw, as their legend names it. */
internal enum class SpendingSeries { Spent, Over }

/**
 * What [TrackBars] draws of [fills] against [tracks], in its legend's order: [SpendingSeries.Spent]
 * where a part spent within what it had, [SpendingSeries.Over] where one spent past it. A part that
 * spent nothing has no bar, so it adds neither.
 */
internal fun spendingSeries(tracks: List<Double>, fills: List<Double>): List<SpendingSeries> {
    val drawn = fills.indices.filter { fills[it] > 0 }
    return buildList {
        if (drawn.any { fills[it] <= tracks[it] }) add(SpendingSeries.Spent)
        if (drawn.any { fills[it] > tracks[it] }) add(SpendingSeries.Over)
    }
}

/**
 * A bar a part of [times] of what the buckets hold at its end, from the range's first part on: what's
 * invested, what's set aside and what isn't spent, stacked from a baseline in that order, each in its
 * bucket's color; what isn't spent below zero hangs under the baseline in red. A part still to come
 * keeps its place, empty. Each part's bar is as its look has it (see [BarLook]).
 */
@Composable
internal fun SoFarBars(times: RangeTimes, bars: List<SoFarBar?>) {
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
        eachBar(bars.size) { index, left, bar ->
            val totals = bars[index] ?: return@eachBar
            val look = times.parts[index].look
            val radius = minOf(bar / 2, SmallRadius.toPx())
            val stacked = listOf(totals.invested, totals.setAside, totals.notSpent.coerceAtLeast(0.0))
            var bottom = scale.baseline
            stackHeights(stacked, scale.perAmount, least, room = scale.baseline).forEachIndexed { bucket, height ->
                if (height > 0) {
                    lookBar(look, colors[bucket], Offset(left, bottom - height + gap), Size(bar, height - gap), radius)
                }
                bottom -= height
            }
            val under = stackHeights(listOf(-totals.notSpent), scale.perAmount, least, size.height - scale.baseline)
                .single()
            if (under > 0) lookBar(look, red, Offset(left, scale.baseline + gap), Size(bar, under - gap), radius)
        }
    }
}

/**
 * Whether [SoFarBars] draws anything for the bar: something invested or set aside, or not spent above
 * zero or under it. A part that put nothing away yet keeps its place, with no bar.
 */
internal val SoFarBar.drawn: Boolean
    get() = invested > 0 || setAside > 0 || notSpent != 0.0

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

/**
 * How a range's bar draws its part: filled once the part is whole; light-filled while it isn't
 * finished yet, running or still to come, as its key says; outlined when it's finished but the range
 * has only part of it.
 */
internal val RangePart.look: BarLook
    get() = when {
        whole -> BarLook.Whole
        !over -> BarLook.NotFinishedYet
        else -> BarLook.PartOf
    }

/** What a part's salary went to, in the order it comes out of it, as [SalaryBars] stacks it. */
internal fun RangePart.salaryStack(): List<Double> = listOf(bills, investments, setAside, spent)

/**
 * The looks besides filled that a chart's bars take, in the order their keys show: those of the
 * [parts] it [draws] a bar for.
 */
internal fun partLookKeys(parts: List<RangePart>, draws: (Int) -> Boolean): List<BarLook> =
    lookKeys(parts.map { it.look }, draws)

// The same, from each part's look alone.
private fun lookKeys(looks: List<BarLook>, draws: (Int) -> Boolean): List<BarLook> {
    val drawn = looks.filterIndexed { index, _ -> draws(index) }.toSet()
    return listOf(BarLook.NotFinishedYet, BarLook.PartOf).filter { it in drawn }
}

/** The keys under a chart of the looks its bars take besides filled ([partLookKeys]). */
@Composable
internal fun PartLooksLegend(parts: List<RangePart>, years: Boolean, draws: (Int) -> Boolean) {
    LooksLegend(partLookKeys(parts, draws), years)
}

/** The keys under a chart of the looks its bars take besides filled: those of [times] it [draws] a bar for. */
@Composable
internal fun PartLooksLegend(times: RangeTimes, draws: (Int) -> Boolean) {
    LooksLegend(lookKeys(times.parts.map { it.look }, draws), times.years)
}

private const val SlotMiddle = 0.5f

private val SmallRadius = 4.dp
private val StackGap = 2.dp

// A stacked part with something in it is a sliver at least.
private val MinPart = 2.dp
private val Dash = 4.dp
