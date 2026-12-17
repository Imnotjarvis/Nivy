package com.nivy.budgets.range

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.budgets.buckets.Bucket
import com.nivy.budgets.buckets.bucketColor
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.ui.R
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.data.monthOf
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.BarLabel
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendMark
import com.nivy.wallet.ui.component.barLabels
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.lightFilled
import com.nivy.wallet.ui.component.outlined
import com.nivy.wallet.ui.component.pointLabel
import com.nivy.wallet.ui.component.roundBar
import java.time.LocalDate

// A range's bar charts: a bar a part, labelled under it by month or year, light-filled or outlined
// where it isn't whole.

/** The labels under a range's bars, and which of them, if any, is the part still running. */
internal class PartLabels(val labels: List<Pair<Float, String>>, val running: Int?)

@Composable
@ReadOnlyComposable
internal fun partLabels(range: BudgetRange): PartLabels {
    val startDay = LocalPeriodState.current.startDayOfMonth
    val points = range.parts.map { partPoint(it, range.step, startDay) }
    val running = range.parts.indexOfFirst { it.running }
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
    val month = monthOf(part.first, startDayOfMonth)
    return if (step == ChartStep.Year) LocalDate.of(month.year, 1, 1) else month.atDay(1)
}

/** How high a range's bars may go, over the highest of the [amounts]: 1 when there's nothing to draw. */
internal fun barsTop(amounts: List<Double>): Double =
    amounts.maxOrNull()?.takeIf { it > 0 }?.times(BarsHeadroom) ?: 1.0

/**
 * A bar a part: the buckets stacked in the order they come out of its salary, as each part's look
 * has them (see [PartLook]), under the salary's line, dashed across its slot.
 */
@Composable
internal fun SalaryBars(parts: List<RangePart>) {
    val buckets = Bucket.entries.map { bucketColor(it) }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(168.dp)
    ) {
        val stacks = parts.map { it.salaryStack() }
        val top = barsTop(parts.indices.map { maxOf(parts[it].salary, stacks[it].sum()) })
        fun h(amount: Double) = (amount.coerceAtLeast(0.0) / top).toFloat() * size.height
        val gap = StackGap.toPx()
        eachBar(parts.size) { index, left, bar ->
            val radius = minOf(bar / 2, SmallRadius.toPx())
            var bottom = size.height
            stacks[index].forEachIndexed { bucket, amount ->
                val height = h(amount)
                if (height > gap) {
                    val topLeft = Offset(left, bottom - height + gap)
                    partBar(parts[index].look, buckets[bucket], topLeft, Size(bar, height - gap), radius)
                }
                bottom -= height
            }
        }
        // Each part's salary, dashed across its slot: what's under it and not stacked wasn't spent,
        // what's over it was spent beyond the salary.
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
 * A bar a part of what it spent, its [fills], as its look has it (see [PartLook]), red past what it
 * had, its [tracks]: a grey tick where that ends, or, once past it, a gap in the bar.
 */
@Composable
internal fun TrackBars(parts: List<RangePart>, tracks: List<Double>, fills: List<Double>, color: Color, height: Dp) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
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
            val radius = minOf(bar / 2, BarRadius.toPx())
            val over = fills[index] > tracks[index]
            val had = h(tracks[index])
            val spent = h(fills[index])
            val fill = if (over) red else color
            partBar(parts[index].look, fill, Offset(left, size.height - spent), Size(bar, spent), radius)
            if (had > 0) {
                val y = size.height - had
                if (over) {
                    // Where the part's money ended.
                    drawLine(panel, Offset(left, y), Offset(left + bar, y), strokeWidth = OverMark.toPx())
                } else {
                    // What the part had: a grey tick, a little wider than the bar.
                    val past = TickPast.toPx()
                    drawLine(
                        Gray,
                        Offset(left - past, y),
                        Offset(left + bar + past, y),
                        strokeWidth = TickWidth.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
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
 * A bar a part of what the buckets hold at its end, from the range's first part on: what's invested,
 * what's set aside and what isn't spent, stacked from a baseline in that order, each in its bucket's
 * color; what isn't spent below zero hangs under the baseline in red. A part still to come keeps its
 * place, empty. Each part's bar is as its look has it (see [PartLook]).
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
            val look = parts[index].look
            val radius = minOf(bar / 2, SmallRadius.toPx())
            val stacked = listOf(totals.invested, totals.setAside, totals.notSpent.coerceAtLeast(0.0))
            var bottom = scale.baseline
            stackHeights(stacked, scale.perAmount, least, room = scale.baseline).forEachIndexed { bucket, height ->
                if (height > 0) {
                    partBar(look, colors[bucket], Offset(left, bottom - height + gap), Size(bar, height - gap), radius)
                }
                bottom -= height
            }
            val under = stackHeights(listOf(-totals.notSpent), scale.perAmount, least, size.height - scale.baseline)
                .single()
            if (under > 0) partBar(look, red, Offset(left, scale.baseline + gap), Size(bar, under - gap), radius)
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
internal enum class PartLook { Whole, NotFinishedYet, PartOf }

internal val RangePart.look: PartLook
    get() = when {
        whole -> PartLook.Whole
        !over -> PartLook.NotFinishedYet
        else -> PartLook.PartOf
    }

/** What a part's salary went to, in the order it comes out of it, as [SalaryBars] stacks it. */
internal fun RangePart.salaryStack(): List<Double> = listOf(bills, investments, setAside, spent)

// A bar, or a piece of a stacked one, [size] big at [topLeft], as its [look] draws it.
private fun DrawScope.partBar(look: PartLook, color: Color, topLeft: Offset, size: Size, radius: Float) {
    if (size.width <= 0f || size.height <= 0f) return
    when (look) {
        PartLook.Whole -> drawRoundRect(color, topLeft, size, CornerRadius(radius))
        PartLook.NotFinishedYet -> lightFilled(roundBar(topLeft, size, radius), color)
        PartLook.PartOf -> outlined(roundBar(topLeft, size, radius), color)
    }
}

/**
 * The looks besides filled that a chart's bars take, in the order their keys show: those of the
 * [parts] it [draws] a bar for.
 */
internal fun partLookKeys(parts: List<RangePart>, draws: (Int) -> Boolean): List<PartLook> {
    val drawn = parts.indices.filter(draws).map { parts[it].look }.toSet()
    return listOf(PartLook.NotFinishedYet, PartLook.PartOf).filter { it in drawn }
}

/**
 * The keys under a chart of the looks its bars take besides filled ([partLookKeys]), in grey, as a
 * look is the same in each color.
 */
@Composable
internal fun PartLooksLegend(parts: List<RangePart>, years: Boolean, draws: (Int) -> Boolean) {
    val keys = partLookKeys(parts, draws)
    if (keys.isEmpty()) return
    Spacer(Modifier.height(12.dp))
    Row(modifier = Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (PartLook.NotFinishedYet in keys) {
            LegendDot(Gray, stringResource(R.string.buckets_not_finished_yet), mark = LegendMark.LightFilled)
        }
        if (keys.size > 1) Spacer(Modifier.width(12.dp))
        if (PartLook.PartOf in keys) {
            val partOf = if (years) R.string.buckets_part_of_the_year else R.string.buckets_part_of_the_month
            LegendDot(Gray, stringResource(partOf), mark = LegendMark.Outlined)
        }
    }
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

private val MaxBar = 28.dp
private val BarRadius = 6.dp
private val SmallRadius = 4.dp
private val StackGap = 2.dp

// A stacked part with something in it is a sliver at least.
private val MinPart = 2.dp
private val OverMark = 2.dp
private val Dash = 4.dp
private val TickWidth = 2.dp
private val TickPast = 2.dp
