package com.nivy.balance.detail

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.Orange
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.ui.component.AddedUpLine
import com.nivy.wallet.ui.component.AddedUpLines
import com.nivy.wallet.ui.component.ChartLabel
import com.nivy.wallet.ui.component.ChartPointRing
import com.nivy.wallet.ui.component.LabelRoom
import com.nivy.wallet.ui.component.approxAmount
import com.nivy.wallet.ui.component.dashedLine
import com.nivy.wallet.ui.component.drawLabel
import com.nivy.wallet.ui.component.heldMarker
import com.nivy.wallet.ui.component.holdPoints
import com.nivy.wallet.ui.component.labelRoom
import com.nivy.wallet.ui.component.likelyAhead
import com.nivy.wallet.ui.component.lineOverArea
import com.nivy.wallet.ui.component.optionalInRuns
import com.nivy.wallet.ui.component.placeLabels
import com.nivy.wallet.ui.component.plannedLine
import com.nivy.wallet.ui.component.pointInRing
import com.nivy.wallet.ui.component.selects
import com.nivy.wallet.ui.component.wholeAmount
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy

/**
 * The period's [balances], a point a step: the first [actual] as they were up to today, then, dashed,
 * as planned payments will take them. Today and the period's last point are marked, with their
 * balances. With the [likely] ones, from today on, the balance ahead is also drawn as likely, less the
 * everyday spending to come, in a band that 8 runs in 10 stay within. Where today's balance would
 * crowd the end's figures, only the end's and the likely end's are written, the legend naming the
 * lines. One that's hidden, today's by its [todayKind] and those ahead with any amount, isn't written,
 * its room kept, so the lines stay as they were. The [held] point is marked; with an [onHold], a finger
 * on the chart tells it which it holds.
 */
@Composable
internal fun MonthBalanceChart(
    balances: List<Double>,
    actual: Int,
    likely: List<Band>? = null,
    held: Int? = null,
    todayKind: AmountKind = AmountKind.Mixed,
    onHold: ((Int?) -> Unit)? = null,
) {
    val line = Nivy
    val planned = Orange
    val guide = Gray
    val ring = MaterialTheme.colorScheme.surfaceVariant
    val measurer = rememberTextMeasurer()
    val label = MaterialTheme.typography.labelSmall.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.ExtraBold,
    )
    // Today's balance and the end's whole, as the likely end's is, so that the labels stay short.
    val todayText = balances.getOrNull(actual - 1)?.let { measurer.measure(wholeAmount(it, todayKind), label) }
    val endText = if (actual < balances.size) measurer.measure(wholeAmount(balances.last()), label) else null
    val likelyText = likely?.lastOrNull()?.let { measurer.measure(approxAmount(it.likely), label) }
    val hold = rememberUpdatedState(onHold)
    val haptics = LocalHapticFeedback.current
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (likely != null) 184.dp else 160.dp)
            .testTag("month_balance_chart")
            .holds(balances.size, haptics, hold)
    ) {
        if (balances.size < 2) return@Canvas
        val values = balances + likely?.flatMap { listOf(it.low, it.high) }.orEmpty()
        val margin = (values.max() - values.min()).coerceAtLeast(1.0) * ChartMargin
        val min = values.min() - margin
        val max = values.max() + margin
        val top = LabelSpace.toPx()
        val bottom = size.height - ChartPointRing.toPx() - (likelyText?.let { it.size.height + LabelGap.toPx() } ?: 0f)
        fun x(index: Int) = index / (balances.size - 1f) * size.width
        fun y(value: Double) = top + ((max - value) / (max - min)).toFloat() * (bottom - top)

        val drawn = mutableListOf<List<Offset>>()
        if (actual > 0) {
            drawn += (0 until actual).map { Offset(x(it), y(balances[it])) }
            lineOverArea(drawn.last(), line, bottom)
        }
        if (likely != null) {
            drawn += likelyAhead(likely, line) { index, amount -> Offset(x(actual - 1 + index), y(amount)) }
            pointInRing(drawn.last().last(), line, ring)
        }
        if (actual < balances.size) {
            drawn += plannedAhead(balances, (actual - 1).coerceAtLeast(0), ::x, ::y, planned, ring)
        }
        val today = if (actual > 0) Offset(x(actual - 1), y(balances[actual - 1])) else null
        if (today != null) {
            if (actual < balances.size) {
                // From the "Today" under the chart up to today's point, clear of the balance over it.
                drawn += listOf(today, Offset(today.x, bottom))
                dashedLine(guide.copy(alpha = GuideAlpha), today, Offset(today.x, bottom), dash = 2.dp)
            }
            pointInRing(today, line, ring)
        }
        val end = Offset(x(balances.lastIndex), y(balances.last()))
        val likelyEnd = likely?.lastOrNull()?.let { Offset(end.x, y(it.likely)) }
        balanceLabels(
            listOf(
                todayText.unlessHidden(todayKind) to today,
                endText.unlessHidden(AmountKind.Mixed) to end,
                likelyText.unlessHidden(AmountKind.Mixed) to likelyEnd,
            ),
            drawn,
            ring,
        )
        // After today, on the planned line.
        held?.takeIf { it in balances.indices }?.let { index ->
            heldMarker(Offset(x(index), y(balances[index])), if (index < actual) line else planned, ring, guide)
        }
    }
}

// The one of [points] a finger on the chart holds goes to the latest [onHold]; no gesture without one.
private fun Modifier.holds(points: Int, haptics: HapticFeedback, onHold: State<((Int?) -> Unit)?>): Modifier =
    if (onHold.value == null) this else holdPoints(points, 0 until points, haptics) { onHold.value?.invoke(it) }

// Today's balance and the end's over their points, the likely end's under its own: [labels] in
// that order, those with no text or point left out, apart and off the [lines]. Where today's, by
// its point, would crowd the end's or the likely end's, by theirs, only those two are written.
private fun DrawScope.balanceLabels(
    labels: List<Pair<TextLayoutResult?, Offset?>>,
    lines: List<List<Offset>>,
    ring: Color,
) {
    val room = labelRoom()
    val written = labels.mapIndexedNotNull { index, (text, point) ->
        if (text == null || point == null) return@mapIndexedNotNull null
        Triple(
            index,
            text,
            ChartLabel(
                point,
                text.size.width.toFloat(),
                text.size.height.toFloat(),
                above = index < labels.lastIndex,
                gapAbove = LabelGap.toPx(),
                gapBelow = LabelGap.toPx(),
            ),
        )
    }
    val today = written.firstOrNull { it.first == 0 }
    val shown = if (today != null && written.any { it !== today && crowds(today.third, it.third, room) }) {
        written - today
    } else {
        written
    }
    placeLabels(shown.map { it.third }, lines, room).forEachIndexed { index, placed ->
        drawLabel(shown[index].second, placed, ring)
    }
}

// This label, or none while amounts of its [kind] are hidden: a **** by a point would say nothing.
private fun TextLayoutResult?.unlessHidden(kind: AmountKind): TextLayoutResult? =
    takeUnless { AmountPrivacy.hides(kind) }

// Whether [label] and [other], each by its point on its own side, come nearer than the room's gap:
// a run of labels side by side, where [label] is the one to leave out.
private fun crowds(label: ChartLabel, other: ChartLabel, room: LabelRoom): Boolean =
    optionalInRuns(listOf(label, other), values = listOf(0.0, 1.0), chosen = null, room = room).first().optional

/**
 * What was [spent] each step of the period, a bar a point: the slot of the [marked] one, the one picked
 * or today's, stands out, the points past the first [actual], still ahead, are stubs, a dot under the
 * [planned] ones, with an expense planned, and a dashed line marks the [average] so far, when there's
 * one, from the first bar to today's: the legend names it, and the finding says it. With an [onPick], a
 * tap or a drag across picks a point, up to the last that has begun; none has in a period still ahead.
 */
@Composable
internal fun DailyBars(
    spent: List<Double>,
    actual: Int,
    marked: Int?,
    planned: Set<Int>,
    average: Double?,
    onPick: ((Int) -> Unit)? = null,
) {
    // Money out, in the text's color: red means over or below zero. In minimal colors the planned
    // days' dots are already the text's color, so the bars are gray there.
    val filled = if (ColorMode.minimal) Gray else MaterialTheme.colorScheme.onSurface
    val highlight = MaterialTheme.colorScheme.surface
    val idle = Gray.copy(alpha = IdleAlpha)
    val dot = Orange
    val pick = rememberUpdatedState(onPick.takeIf { actual > 0 })
    val haptics = LocalHapticFeedback.current
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .testTag("month_daily_bars")
            .selects(spent.size, pick, haptics, last = actual - 1)
    ) {
        if (spent.isEmpty()) return@Canvas
        val slot = size.width / spent.size
        val bar = minOf(slot * DayBarFraction, MaxBarWidth.toPx())
        val bottom = size.height - DotSpace.toPx()
        val max = spent.max().takeIf { it > 0 }?.times(BarHeadroom) ?: 1.0
        fun height(amount: Double) = (amount / max).toFloat() * (bottom - BarTop.toPx())
        if (marked != null) {
            drawRoundRect(
                highlight,
                topLeft = Offset(marked * slot, 0f),
                size = Size(slot, size.height),
                cornerRadius = CornerRadius(SlotRadius.toPx()),
            )
        }
        spent.forEachIndexed { index, amount ->
            val left = index * slot + (slot - bar) / 2
            val happened = index < actual
            val h = if (happened) height(amount).coerceAtLeast(Stub.toPx()) else Stub.toPx()
            drawRoundRect(
                if (happened && amount > 0) filled else idle,
                topLeft = Offset(left, bottom - h),
                size = Size(bar, h),
                cornerRadius = CornerRadius(bar / 2),
            )
            if (index in planned) {
                drawCircle(dot, PlannedDot.toPx(), Offset(left + bar / 2, size.height - PlannedDot.toPx()))
            }
        }
        if (average != null && actual > 0) {
            val y = bottom - height(average)
            dashedLine(Gray, Offset(0f, y), Offset(actual * slot, y), width = 1.5.dp, dash = 3.2.dp)
        }
    }
}

/**
 * What was spent by each day, added up: the [current] month's so far over the whole month before's,
 * the [previous], marked where it was on the day it's compared at, [comparedAt]. With the [ahead]
 * bands, from today to the month's last day, the month's likely spending to its end too. The days under
 * it are the longer month's.
 */
@Composable
internal fun PaceChart(current: List<Double>, previous: List<Double>, comparedAt: Int?, ahead: List<Band>? = null) {
    val day = current.lastIndex
    val days = maxOf(previous.size, current.size, if (ahead != null) day + ahead.size else 0)
    AddedUpLines(
        count = days,
        // This month's spending in the text's color, the month before's gray under it.
        lines = listOf(AddedUpLine(current, MaterialTheme.colorScheme.onSurface)),
        currency = null,
        before = previous,
        comparedAt = comparedAt,
        ahead = ahead,
    )
    PaceAxis(day, days)
}

/**
 * The [balances] from the step [from] on, as planned: each holds until a planned payment's day, then
 * steps to it. The last is marked. Gives the points the steps go through.
 */
private fun DrawScope.plannedAhead(
    balances: List<Double>,
    from: Int,
    x: (Int) -> Float,
    y: (Double) -> Float,
    color: Color,
    ring: Color,
): List<Offset> {
    val steps = listOf(Offset(x(from), y(balances[from]))) + (from + 1 until balances.size).flatMap { index ->
        listOf(Offset(x(index), y(balances[index - 1])), Offset(x(index), y(balances[index])))
    }
    plannedLine(steps, color)
    pointInRing(steps.last(), color, ring)
    return steps
}

private const val ChartMargin = 0.15
private const val GuideAlpha = 0.5f
private const val IdleAlpha = 0.25f
private const val DayBarFraction = 0.6f
private const val BarHeadroom = 1.1
private val LabelSpace = 28.dp
private val LabelGap = 8.dp
private val SlotRadius = 6.dp
private val DotSpace = 10.dp
private val BarTop = 8.dp
private val Stub = 2.dp
private val MaxBarWidth = 16.dp
private val PlannedDot = 3.dp
