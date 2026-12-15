package com.nivy.balance.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.Orange
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.ui.component.ChartLabel
import com.nivy.wallet.ui.component.ChartPointRing
import com.nivy.wallet.ui.component.LabelRoom
import com.nivy.wallet.ui.component.LikelyBandAlpha
import com.nivy.wallet.ui.component.approxAmount
import com.nivy.wallet.ui.component.chartLine
import com.nivy.wallet.ui.component.drawLabel
import com.nivy.wallet.ui.component.heldMarker
import com.nivy.wallet.ui.component.holdPoints
import com.nivy.wallet.ui.component.labelRoom
import com.nivy.wallet.ui.component.likelyStroke
import com.nivy.wallet.ui.component.lineOverArea
import com.nivy.wallet.ui.component.optionalInRuns
import com.nivy.wallet.ui.component.placeLabels
import com.nivy.wallet.ui.component.pointInRing
import com.nivy.wallet.ui.component.wholeAmount
import com.nivy.wallet.utils.format

/**
 * The period's balance, a point a step: as it was up to today, then, dashed, as planned payments
 * will take it. Today and the period's last point are marked, with their balances. With an outlook,
 * the balance ahead is also drawn as likely, less the everyday spending to come, in a band that 8
 * runs in 10 stay within. Where today's balance would crowd the end's figures, only the end's and
 * the likely end's are written, the legend naming the lines. The [held] point is marked; a finger
 * on the chart tells [onHold] which it holds.
 */
@Composable
internal fun MonthBalanceChart(
    detail: MonthDetail,
    held: Int? = null,
    onHold: (Int?) -> Unit = {},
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
    val balances = detail.balances
    val actual = detail.actualPoints
    // Only while the month runs: it has days so far and days ahead.
    val outlook = detail.outlook
    // Today's balance and the end's whole, as the likely end's is, so that the labels stay short.
    val todayText = balances.getOrNull(actual - 1)?.let { measurer.measure(wholeAmount(it), label) }
    val endText = if (actual < balances.size) measurer.measure(wholeAmount(balances.last()), label) else null
    val likelyText = outlook?.balances?.lastOrNull()?.let { measurer.measure(approxAmount(it.likely), label) }
    val hold by rememberUpdatedState(onHold)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (outlook != null) 184.dp else 160.dp)
            .testTag("month_balance_chart")
            .holdPoints(balances.size, balances.indices) { hold(it) }
    ) {
        if (balances.size < 2) return@Canvas
        val values = balances + outlook?.balances?.flatMap { listOf(it.low, it.high) }.orEmpty()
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
            lineOverArea(drawn.last(), line, top, bottom)
        }
        if (outlook != null) drawn += likelyAhead(outlook.balances, actual - 1, ::x, ::y, line, ring)
        if (actual < balances.size) {
            drawn += plannedAhead(balances, (actual - 1).coerceAtLeast(0), ::x, ::y, planned, ring)
        }
        val today = if (actual > 0) Offset(x(actual - 1), y(balances[actual - 1])) else null
        if (today != null) {
            if (actual < balances.size) {
                // From the "Today" under the chart up to today's point, clear of the balance over it.
                drawn += listOf(today, Offset(today.x, bottom))
                drawLine(
                    guide.copy(alpha = GuideAlpha),
                    today,
                    Offset(today.x, bottom),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(Dot.toPx(), Dot.toPx())),
                )
            }
            point(today, line, ring)
        }
        val end = Offset(x(balances.lastIndex), y(balances.last()))
        val likelyEnd = outlook?.balances?.lastOrNull()?.let { Offset(end.x, y(it.likely)) }
        balanceLabels(listOf(todayText to today, endText to end, likelyText to likelyEnd), drawn, ring)
        // After today, on the planned line.
        held?.takeIf { it in balances.indices }?.let { index ->
            heldMarker(Offset(x(index), y(balances[index])), if (index < actual) line else planned, ring, guide)
        }
    }
}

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

// Whether [label] and [other], each by its point on its own side, come nearer than the room's gap:
// a run of labels side by side, where [label] is the one to leave out.
private fun crowds(label: ChartLabel, other: ChartLabel, room: LabelRoom): Boolean =
    optionalInRuns(listOf(label, other), values = listOf(0.0, 1.0), chosen = null, room = room).first().optional

/**
 * What was spent each step of the period, a bar a point: today's slot stands out, the points ahead
 * are stubs with a dot where an expense is planned, and a dashed line marks the [average] so far.
 */
@Composable
internal fun DailyBars(detail: MonthDetail, average: Double?, currency: String) {
    // Money out, in the text's color: red means over or below zero. In minimal colors the planned
    // days' dots are already the text's color, so the bars are gray there.
    val spent = if (ColorMode.minimal) Gray else MaterialTheme.colorScheme.onSurface
    val highlight = MaterialTheme.colorScheme.surface
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val idle = Gray.copy(alpha = IdleAlpha)
    val planned = Orange
    val measurer = rememberTextMeasurer()
    val averageText = average?.let {
        measurer.measure(
            stringResource(R.string.month_average_short, it.format(currency)),
            MaterialTheme.typography.labelSmall.copy(color = Gray),
        )
    }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .testTag("month_daily_bars")
    ) {
        val points = detail.points
        if (points.isEmpty()) return@Canvas
        val slot = size.width / points.size
        val bar = minOf(slot * DayBarFraction, MaxBarWidth.toPx())
        val bottom = size.height - DotSpace.toPx()
        val max = (detail.spentByPoint.maxOrNull() ?: 0.0).takeIf { it > 0 }?.times(BarHeadroom) ?: 1.0
        fun height(amount: Double) = (amount / max).toFloat() * (bottom - BarTop.toPx())
        val todayIndex = detail.todayPoint
        if (todayIndex != null) {
            drawRoundRect(
                highlight,
                topLeft = Offset(todayIndex * slot, 0f),
                size = Size(slot, size.height),
                cornerRadius = CornerRadius(SlotRadius.toPx()),
            )
        }
        points.forEachIndexed { index, point ->
            val left = index * slot + (slot - bar) / 2
            val amount = detail.spentByPoint[index]
            val happened = index < detail.actualPoints
            val h = if (happened) height(amount).coerceAtLeast(Stub.toPx()) else Stub.toPx()
            drawRoundRect(
                if (happened && amount > 0) spent else idle,
                topLeft = Offset(left, bottom - h),
                size = Size(bar, h),
                cornerRadius = CornerRadius(bar / 2),
            )
            val closing = detail.closingDay(index)
            if (detail.plannedDays.any { it in point..closing }) {
                drawCircle(planned, PlannedDot.toPx(), Offset(left + bar / 2, size.height - PlannedDot.toPx()))
            }
        }
        if (average != null && average > 0 && detail.actualPoints > 0) {
            val y = bottom - height(average)
            val end = detail.actualPoints * slot
            drawLine(
                Gray,
                Offset(0f, y),
                Offset(end, y),
                strokeWidth = AverageWidth.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(Dash.toPx() * 0.8f, Dash.toPx() * 0.8f)),
            )
            averageText?.let { text ->
                // After the line's end, or, where there's no room, over the line at the right.
                val after = end + LabelGap.toPx()
                if (after + text.size.width <= size.width) {
                    drawText(text, topLeft = Offset(after, y - text.size.height / 2f))
                } else {
                    val at = Offset(size.width - text.size.width, y - text.size.height - Stub.toPx())
                    val behind = (0 until detail.actualPoints).any { index ->
                        val right = index * slot + (slot + bar) / 2
                        right > at.x && bottom - height(detail.spentByPoint[index]) < at.y + text.size.height
                    }
                    labelOverBars(text, at, panel.takeIf { behind })
                }
            }
        }
    }
}

/**
 * What was spent by each day, added up: this month so far over the whole month before. With the
 * [ahead] bands, from today to the month's [days], the month's likely spending to its end too.
 */
@Composable
internal fun PaceChart(pace: Pace, ahead: List<Band>? = null, days: Int = 0) {
    // This month's spending in the text's color, the month before's gray under it.
    val now = MaterialTheme.colorScheme.onSurface
    val before = Gray
    val ring = MaterialTheme.colorScheme.surfaceVariant
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
            .testTag("month_pace_chart")
    ) {
        val count = maxOf(pace.previous.size, pace.current.size, if (ahead != null) days else 0)
        if (count < 2) return@Canvas
        val highest = maxOf(pace.previous.lastOrNull() ?: 0.0, pace.current.last(), ahead?.lastOrNull()?.high ?: 0.0)
        val max = highest.takeIf { it > 0 }?.times(BarHeadroom) ?: 1.0
        val top = ChartPointRing.toPx()
        val bottom = size.height - ChartPointRing.toPx()
        fun x(index: Int) = index / (count - 1f) * size.width
        fun y(value: Double) = bottom - (value / max).toFloat() * (bottom - top)
        fun points(values: List<Double>) = values.indices.map { Offset(x(it), y(values[it])) }
        if (pace.previous.size > 1) chartLine(points(pace.previous), before, PlannedWidth)
        val day = pace.current.lastIndex
        if (ahead != null && ahead.size > 1) likelyAhead(ahead, day, ::x, ::y, now, ring, small = true)
        if (pace.current.size > 1) chartLine(points(pace.current), now)
        pace.previous.getOrNull(day)?.let { point(Offset(x(day), y(it)), before, ring, small = true) }
        point(Offset(x(day), y(pace.current.last())), now, ring)
    }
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
    val path = Path().apply {
        moveTo(steps.first().x, steps.first().y)
        steps.drop(1).forEach { lineTo(it.x, it.y) }
    }
    drawPath(
        path,
        color,
        style = Stroke(
            PlannedWidth.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(Dash.toPx(), Dash.toPx())),
        ),
    )
    point(steps.last(), color, ring)
    return steps
}

/**
 * From the step [from] on, [bands] a step: the band 8 runs in 10 stay within, the likely line
 * through it, dotted, and its end, marked. Gives the likely line's points.
 */
private fun DrawScope.likelyAhead(
    bands: List<Band>,
    from: Int,
    x: (Int) -> Float,
    y: (Double) -> Float,
    color: Color,
    ring: Color,
    small: Boolean = false,
): List<Offset> {
    val band = Path().apply {
        moveTo(x(from), y(bands[0].high))
        for (step in 1..bands.lastIndex) lineTo(x(from + step), y(bands[step].high))
        for (step in bands.lastIndex downTo 0) lineTo(x(from + step), y(bands[step].low))
        close()
    }
    drawPath(band, color.copy(alpha = LikelyBandAlpha))
    val points = bands.indices.map { step -> Offset(x(from + step), y(bands[step].likely)) }
    val likely = Path().apply {
        moveTo(points.first().x, points.first().y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
    }
    drawPath(likely, color, style = likelyStroke())
    point(points.last(), color, ring, small)
    return points
}

// A label over the bars: on a patch of [backing], the panel's color, where bars stand behind it.
private fun DrawScope.labelOverBars(text: TextLayoutResult, at: Offset, backing: Color?) {
    if (backing != null) {
        val pad = Stub.toPx()
        drawRoundRect(
            backing,
            topLeft = Offset(at.x - pad, at.y),
            size = Size(text.size.width + 2 * pad, text.size.height.toFloat()),
            cornerRadius = CornerRadius(pad),
        )
    }
    drawText(text, topLeft = at)
}

// A point on a line, in its ring; a smaller one where the line isn't the chart's own.
private fun DrawScope.point(center: Offset, color: Color, ring: Color, small: Boolean = false) {
    if (small) pointInRing(center, color, ring, SmallPoint, SmallRing) else pointInRing(center, color, ring)
}

private const val ChartMargin = 0.15
private const val GuideAlpha = 0.5f
private const val IdleAlpha = 0.25f
private const val DayBarFraction = 0.6f
private const val BarHeadroom = 1.1
private val LabelSpace = 28.dp
private val LabelGap = 8.dp
private val PlannedWidth = 2.5.dp
private val AverageWidth = 1.5.dp
private val Dash = 4.dp
private val Dot = 2.dp
private val SmallRing = 6.dp
private val SmallPoint = 3.5.dp
private val SlotRadius = 6.dp
private val DotSpace = 10.dp
private val BarTop = 8.dp
private val Stub = 2.dp
private val MaxBarWidth = 16.dp
private val PlannedDot = 3.dp
