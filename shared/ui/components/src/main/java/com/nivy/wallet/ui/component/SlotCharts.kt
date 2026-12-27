package com.nivy.wallet.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.haptics.pointPassed
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import kotlin.math.abs

// Charts of equal slots, a month's each on Trends, a bucket's in Insights' answers: income beside
// spending, what was saved, the share of it, and spending in parts. A slot picked out stands out on
// the panel; with an onSelect, a tap or a drag across picks one.

/**
 * The slot under a tap, or a drag across, a chart of [count] equal slots goes to [onSelect], those before
 * the [first] that can be chosen as that one, and those after the [last] as that. The phone ticks through
 * [haptics] at each slot a drag moves to, not at a tap or where a drag starts. The latest callback is read
 * each time, as gestures started anew for each would end a drag; a chart without one takes no gestures.
 */
fun Modifier.selects(
    count: Int,
    onSelect: State<((Int) -> Unit)?>,
    haptics: HapticFeedback,
    first: Int = 0,
    last: Int = count - 1,
): Modifier {
    if (onSelect.value == null || count == 0) return this
    fun select(x: Float, width: Int): Int {
        val slot = (x / width * count).toInt().coerceIn(first, count - 1).coerceAtMost(last)
        onSelect.value?.invoke(slot)
        return slot
    }
    return this
        .pointerInput(count, first, last) { detectTapGestures { select(it.x, size.width) } }
        .pointerInput(count, first, last, haptics) {
            var slot = 0
            detectHorizontalDragGestures(onDragStart = { slot = select(it.x, size.width) }) { change, _ ->
                val moved = select(change.position.x, size.width)
                if (moved != slot) haptics.pointPassed()
                slot = moved
            }
        }
}

/** The slot at [index] of a chart's [count], picked out in the panel's lighter or darker shade, [color]. */
fun DrawScope.pickedSlot(index: Int, count: Int, color: Color) {
    val width = size.width / count
    drawRoundRect(
        color,
        topLeft = Offset(index * width, 0f),
        size = Size(width, size.height),
        cornerRadius = CornerRadius(SlotRadius.toPx()),
    )
}

/**
 * Income beside expenses, slot by slot, in green and in the text's color as on Home's cards; each
 * slot's bars as its [looks] has them, filled without one. The bars hidden by [incomeKind] or
 * [expensesKind] beside others that show are left out ([AmountPrivacy.hidesBeside]), the others then in
 * the middle of their slots.
 */
@Composable
fun PairedBars(
    income: List<Double>,
    expenses: List<Double>,
    selected: Int?,
    modifier: Modifier = Modifier,
    looks: List<BarLook>? = null,
    incomeKind: AmountKind = AmountKind.Mixed,
    expensesKind: AmountKind = AmountKind.Mixed,
    onSelect: ((Int) -> Unit)? = null,
) {
    val hidesIncome = AmountPrivacy.hidesBeside(incomeKind, expensesKind)
    val hidesExpenses = AmountPrivacy.hidesBeside(expensesKind, incomeKind)
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val incomeColor = incomeGreen(panel)
    val expenseColor = MaterialTheme.colorScheme.onSurface
    val highlight = MaterialTheme.colorScheme.surface
    val select = rememberUpdatedState(onSelect)
    val haptics = LocalHapticFeedback.current
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(BarsHeight)
            .testTag("income_expense_chart")
            .selects(income.size, select, haptics)
    ) {
        if (income.isEmpty()) return@Canvas
        val width = size.width / income.size
        val bar = width * PairedBarFraction
        val gap = BarGap.toPx()
        val shown = listOfNotNull(income.takeUnless { hidesIncome }, expenses.takeUnless { hidesExpenses })
        val max = shown.maxOf { it.max() }.takeIf { it > 0 }?.times(Headroom) ?: 1.0
        if (selected != null) pickedSlot(selected, income.size, highlight)
        // A bar standing on the chart's bottom.
        fun bar(index: Int, amount: Double, color: Color, left: Float) {
            val height = (amount / max).toFloat() * size.height
            val look = looks?.getOrNull(index) ?: BarLook.Whole
            lookBar(look, color, Offset(left, size.height - height), Size(bar, height), minOf(bar, height) / 2)
        }
        income.indices.forEach { index ->
            val start = index * width
            when {
                hidesIncome -> bar(index, expenses[index], expenseColor, start + (width - bar) / 2)
                hidesExpenses -> bar(index, income[index], incomeColor, start + (width - bar) / 2)
                else -> {
                    val left = start + (width - 2 * bar - gap) / 2
                    bar(index, income[index], incomeColor, left)
                    bar(index, expenses[index], expenseColor, left + bar + gap)
                }
            }
        }
    }
}

/**
 * What was saved, slot by slot, up in green or, where more went out, down in red, and the [average]
 * dashed; each slot's bar as its [looks] has it, filled without one.
 */
@Composable
fun SavedBars(
    saved: List<Double>,
    average: Double?,
    selected: Int?,
    modifier: Modifier = Modifier,
    looks: List<BarLook>? = null,
    onSelect: ((Int) -> Unit)? = null,
) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val up = incomeGreen(panel)
    val down = expenseRed(panel)
    val highlight = MaterialTheme.colorScheme.surface
    val select = rememberUpdatedState(onSelect)
    val haptics = LocalHapticFeedback.current
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(BarsHeight)
            .testTag("saved_chart")
            .selects(saved.size, select, haptics)
    ) {
        if (saved.isEmpty()) return@Canvas
        val width = size.width / saved.size
        val bar = width * SlotBarFraction
        val highest = saved.max().coerceAtLeast(0.0)
        val lowest = -saved.min().coerceAtMost(0.0)
        val span = (highest + lowest).takeIf { it > 0 } ?: 1.0
        val zero = (highest / span).toFloat() * size.height
        if (selected != null) pickedSlot(selected, saved.size, highlight)
        saved.forEachIndexed { index, amount ->
            val height = (abs(amount) / span).toFloat() * size.height
            lookBar(
                looks?.getOrNull(index) ?: BarLook.Whole,
                if (amount >= 0) up else down,
                topLeft = Offset(index * width + (width - bar) / 2, if (amount >= 0) zero - height else zero),
                size = Size(bar, height),
                radius = minOf(bar, height) / 2,
            )
        }
        drawLine(Gray.copy(alpha = ZeroAlpha), Offset(0f, zero), Offset(size.width, zero), ZeroWidth.toPx())
        if (average != null) {
            val y = zero - (average / span).toFloat() * size.height
            dashedLine(Gray, Offset(0f, y), Offset(size.width, y), AverageWidth)
        }
    }
}

/**
 * The share of income saved, slot by slot, a gap where nothing came in, red points below nothing
 * saved; the [average] dashed, and the selected slot's share over its point, as [written], or
 * [writtenUnder] it, as for a point the line comes down to: its room is then under the line.
 */
@Composable
fun RateLine(
    rates: List<Double?>,
    average: Double?,
    selected: Int?,
    modifier: Modifier = Modifier,
    written: (Double) -> String = ::percent,
    writtenUnder: Boolean = false,
    onSelect: ((Int) -> Unit)? = null,
) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val line = incomeGreen(panel)
    val below = expenseRed(panel)
    val highlight = MaterialTheme.colorScheme.surface
    val measurer = rememberTextMeasurer()
    val label = MaterialTheme.typography.labelSmall.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.ExtraBold,
    )
    val chosen = selected?.let(rates::getOrNull)?.let { measurer.measure(written(it), label) }
    val select = rememberUpdatedState(onSelect)
    val haptics = LocalHapticFeedback.current
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(RateHeight)
            .testTag("rate_chart")
            .selects(rates.size, select, haptics)
    ) {
        val known = rates.filterNotNull()
        if (known.isEmpty()) return@Canvas
        val shareRoom = (chosen?.size?.height ?: 0) + LabelGap.toPx()
        val top = ChartPointRing.toPx() + if (writtenUnder) 0f else shareRoom
        val bottom = size.height - ChartPointRing.toPx() - if (writtenUnder) shareRoom else 0f
        val max = maxOf(known.max(), 0.0) + RateMargin
        val min = minOf(known.min(), 0.0) - RateMargin
        val width = size.width / rates.size
        fun x(index: Int) = index * width + width / 2
        fun y(rate: Double) = top + ((max - rate) / (max - min)).toFloat() * (bottom - top)

        if (selected != null) pickedSlot(selected, rates.size, highlight)
        val across = listOf(listOf(Offset(0f, y(0.0)), Offset(size.width, y(0.0)))) +
            listOfNotNull(average?.let { listOf(Offset(0f, y(it)), Offset(size.width, y(it))) })
        drawLine(Gray.copy(alpha = ZeroAlpha), across[0][0], across[0][1], ZeroWidth.toPx())
        across.getOrNull(1)?.let { dashedLine(Gray, it[0], it[1], AverageWidth) }
        // The line runs through the slots with income, broken where one has none.
        val runs = rateRuns(rates).map { run -> run.map { Offset(x(it), y(checkNotNull(rates[it]))) } }
        runs.forEach { run -> chartLine(run, line, RateWidth) }
        rates.forEachIndexed { index, rate ->
            if (rate == null) return@forEachIndexed
            val color = if (rate < 0) below else line
            val center = Offset(x(index), y(rate))
            if (index == selected) {
                pointInRing(center, color, panel)
            } else {
                drawCircle(color, RatePoint.toPx(), center)
            }
        }
        val rate = selected?.let(rates::getOrNull)
        if (chosen != null && rate != null) {
            // By its point, off the line and the zero and average across: on the selected slot.
            val share = ChartLabel(
                Offset(x(selected), y(rate)),
                chosen.size.width.toFloat(),
                chosen.size.height.toFloat(),
                above = !writtenUnder,
                gapAbove = LabelGap.toPx(),
                gapBelow = LabelGap.toPx(),
            )
            drawLabel(chosen, placeLabels(listOf(share), runs + across, labelRoom()).single(), highlight)
        }
    }
}

// The runs of slots with a rate, by index: the rate's line breaks where a slot has none.
private fun rateRuns(rates: List<Double?>): List<List<Int>> =
    rates.indices.fold(listOf(emptyList<Int>())) { runs, index ->
        when {
            rates[index] != null -> runs.dropLast(1) + listOf(runs.last() + index)
            runs.last().isEmpty() -> runs
            else -> runs + listOf(emptyList())
        }
    }.filter { it.isNotEmpty() }

/**
 * Each slot's bar of the [series], stacked from the bottom, in [colors], parted by thin gaps; each
 * slot's bar as its [looks] has it, filled without one.
 */
@Composable
fun StackedBars(
    series: List<List<Double>>,
    colors: List<Color>,
    selected: Int?,
    tag: String,
    modifier: Modifier = Modifier,
    height: Dp = BarsHeight,
    looks: List<BarLook>? = null,
    onSelect: ((Int) -> Unit)? = null,
) {
    val gap = MaterialTheme.colorScheme.surfaceVariant
    val highlight = MaterialTheme.colorScheme.surface
    val count = series.firstOrNull()?.size ?: 0
    val select = rememberUpdatedState(onSelect)
    val haptics = LocalHapticFeedback.current
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .testTag(tag)
            .selects(count, select, haptics)
    ) {
        if (count == 0) return@Canvas
        val width = size.width / count
        val bar = width * SlotBarFraction
        val radius = minOf(StackRadius.toPx(), bar / 2)
        val highest = (0 until count).maxOf { slot -> series.sumOf { it[slot] } }
        val max = highest.takeIf { it > 0 }?.times(Headroom) ?: 1.0
        if (selected != null) pickedSlot(selected, count, highlight)
        for (slot in 0 until count) {
            val left = slot * width + (width - bar) / 2
            val look = looks?.getOrNull(slot) ?: BarLook.Whole
            var bottom = size.height
            series.forEachIndexed { index, values ->
                val h = (values[slot] / max).toFloat() * size.height
                if (h <= 0) return@forEachIndexed
                if (look == BarLook.Whole) {
                    lookBar(look, colors[index], Offset(left, bottom - h), Size(bar, h), radius)
                    drawLine(gap, Offset(left, bottom - h), Offset(left + bar, bottom - h), StackGap.toPx())
                } else {
                    // Its edge is all of its mark, so the gap is left over it, never drawn on it.
                    val part = h - StackGap.toPx()
                    lookBar(look, colors[index], Offset(left, bottom - part), Size(bar, part), radius)
                }
                bottom -= h
            }
        }
    }
}

private const val Headroom = 1.08
private const val ZeroAlpha = 0.5f
private const val SlotBarFraction = 0.55f
private const val PairedBarFraction = 0.28f
private const val RateMargin = 0.05
private val BarsHeight = 130.dp
private val RateHeight = 130.dp
private val SlotRadius = 8.dp
private val RateWidth = 2.5.dp
private val RatePoint = 3.dp
private val ZeroWidth = 1.dp
private val AverageWidth = 1.5.dp
private val LabelGap = 8.dp
private val BarGap = 2.dp
private val StackRadius = 4.dp
private val StackGap = 2.dp
