package com.nivy.balance.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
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
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.Orange
import com.nivy.design.system.colors.expenseRed
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.ui.component.ChartPointRing
import com.nivy.wallet.ui.component.LikelyBandAlpha
import com.nivy.wallet.ui.component.approxAmount
import com.nivy.wallet.ui.component.chartLine
import com.nivy.wallet.ui.component.likelyStroke
import com.nivy.wallet.ui.component.lineOverArea
import com.nivy.wallet.ui.component.pointInRing
import com.nivy.wallet.utils.format
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.ceil

/**
 * The period's balance, a point a step: as it was up to today, then, dashed, as planned payments
 * will take it. Today and the period's last point are marked, with their balances. With an outlook,
 * the balance ahead is also drawn as likely, less the everyday spending to come, in a band that 8
 * runs in 10 stay within.
 */
@Composable
internal fun MonthBalanceChart(detail: MonthDetail, currency: String) {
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
    val todayText = balances.getOrNull(actual - 1)?.let { measurer.measure(it.format(currency), label) }
    val endText = if (actual < balances.size) measurer.measure(balances.last().format(currency), label) else null
    val likelyText = outlook?.balances?.lastOrNull()?.let { measurer.measure(approxAmount(it.likely), label) }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (outlook != null) 184.dp else 160.dp)
            .testTag("month_balance_chart")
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

        if (actual > 0) {
            lineOverArea((0 until actual).map { Offset(x(it), y(balances[it])) }, line, top, bottom)
        }
        if (outlook != null) likelyAhead(outlook.balances, actual - 1, ::x, ::y, line, ring, likelyText)
        if (actual < balances.size) {
            // The end's balance goes under its point where over it it would meet today's.
            val under = todayText != null && endText != null && actual > 0 && meet(
                todayText,
                Offset(x(actual - 1), y(balances[actual - 1])),
                endText,
                Offset(x(balances.lastIndex), y(balances.last())),
            )
            plannedAhead(balances, (actual - 1).coerceAtLeast(0), ::x, ::y, planned, ring, endText, under)
        }
        if (actual > 0) {
            val today = Offset(x(actual - 1), y(balances[actual - 1]))
            if (actual < balances.size) {
                // From the "Today" under the chart up to today's point, clear of the balance over it.
                drawLine(
                    guide.copy(alpha = GuideAlpha),
                    today,
                    Offset(today.x, bottom),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(Dot.toPx(), Dot.toPx())),
                )
            }
            point(today, line, ring)
            todayText?.let { text -> labelAbove(text, today) }
        }
    }
}

/**
 * What was spent each step of the period, a bar a point: today's slot stands out, the points ahead
 * are stubs with a dot where an expense is planned, and a dashed line marks the [average] so far.
 */
@Composable
internal fun DailyBars(detail: MonthDetail, average: Double?, currency: String) {
    val spent = expenseRed(MaterialTheme.colorScheme.surfaceVariant)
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
    val now = expenseRed(MaterialTheme.colorScheme.surfaceVariant)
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
        if (ahead != null && ahead.size > 1) likelyAhead(ahead, day, ::x, ::y, now, ring, label = null, small = true)
        if (pace.current.size > 1) chartLine(points(pace.current), now)
        pace.previous.getOrNull(day)?.let { point(Offset(x(day), y(it)), before, ring, small = true) }
        point(Offset(x(day), y(pace.current.last())), now, ring)
    }
}

/**
 * The [balances] from the step [from] on, as planned: each holds until a planned payment's day, then
 * steps to it. The last is marked, with [label] over it, or [under] it.
 */
private fun DrawScope.plannedAhead(
    balances: List<Double>,
    from: Int,
    x: (Int) -> Float,
    y: (Double) -> Float,
    color: Color,
    ring: Color,
    label: TextLayoutResult?,
    under: Boolean = false,
) {
    val path = Path().apply {
        moveTo(x(from), y(balances[from]))
        for (index in from + 1 until balances.size) {
            lineTo(x(index), y(balances[index - 1]))
            lineTo(x(index), y(balances[index]))
        }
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
    val end = Offset(x(balances.lastIndex), y(balances.last()))
    point(end, color, ring)
    label?.let {
        val top = if (under) {
            (end.y + LabelGap.toPx()).coerceAtMost(size.height - it.size.height)
        } else {
            end.y - it.size.height - LabelGap.toPx()
        }
        drawText(it, topLeft = Offset(size.width - it.size.width, top))
    }
}

// Whether [today]'s label, centered over its point, meets the [end]'s, over its point at the right edge.
private fun DrawScope.meet(
    today: TextLayoutResult,
    todayPoint: Offset,
    end: TextLayoutResult,
    endPoint: Offset,
): Boolean {
    val todayLeft = (todayPoint.x - today.size.width / 2f)
        .coerceIn(0f, (size.width - today.size.width).coerceAtLeast(0f))
    val endLeft = size.width - end.size.width
    val apart = abs((todayPoint.y - today.size.height) - (endPoint.y - end.size.height))
    return todayLeft + today.size.width > endLeft && apart < maxOf(today.size.height, end.size.height)
}

/**
 * From the step [from] on, [bands] a step: the band 8 runs in 10 stay within, the likely line
 * through it, dotted, and its end, marked, with [label] under it.
 */
private fun DrawScope.likelyAhead(
    bands: List<Band>,
    from: Int,
    x: (Int) -> Float,
    y: (Double) -> Float,
    color: Color,
    ring: Color,
    label: TextLayoutResult?,
    small: Boolean = false,
) {
    val band = Path().apply {
        moveTo(x(from), y(bands[0].high))
        for (step in 1..bands.lastIndex) lineTo(x(from + step), y(bands[step].high))
        for (step in bands.lastIndex downTo 0) lineTo(x(from + step), y(bands[step].low))
        close()
    }
    drawPath(band, color.copy(alpha = LikelyBandAlpha))
    val likely = Path().apply {
        moveTo(x(from), y(bands[0].likely))
        for (step in 1..bands.lastIndex) lineTo(x(from + step), y(bands[step].likely))
    }
    drawPath(likely, color, style = likelyStroke())
    val end = Offset(x(from + bands.lastIndex), y(bands.last().likely))
    point(end, color, ring, small)
    label?.let { drawText(it, topLeft = Offset(size.width - it.size.width, end.y + LabelGap.toPx())) }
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

// A label centered over a point, kept inside the chart.
private fun DrawScope.labelAbove(text: TextLayoutResult, point: Offset) {
    val x = (point.x - text.size.width / 2f).coerceIn(0f, (size.width - text.size.width).coerceAtLeast(0f))
    drawText(text, topLeft = Offset(x, point.y - text.size.height - LabelGap.toPx()))
}

private const val MaxLabels = 6
private const val MonthsInYear = 12
private const val DaysInWeek = 7
private const val SlotMiddle = 0.5f

// A date between the first and the last, kept inside the chart, meets neither nearer than this.
private const val DateEdgeRoom = 0.25f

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

/** What a label under the bars shows of its point: the day's number, its date, the month's name, the year. */
internal enum class BarLabel { DayNumber, Date, MonthName, Year }

/**
 * The labels under a bar for each of the [points], each its point's index and what it shows, so
 * that they never meet: a calendar month's days a week apart and its last; other days, the first
 * and the last, and each 1st of a month clear of both; up to a year of months, at most six names;
 * more, the year at each January; years, at most six.
 */
internal fun barLabels(points: List<LocalDate>, step: ChartStep): List<Pair<Int, BarLabel>> {
    if (points.isEmpty()) return emptyList()
    val last = points.lastIndex
    fun every(label: BarLabel) = (0..last step ceil(points.size / MaxLabels.toDouble()).toInt()).map { it to label }
    return when {
        step == ChartStep.Day && points.first().dayOfMonth == 1 && points.first().month == points.last().month ->
            ((0..last step DaysInWeek).filter { last - it >= DaysInWeek / 2 } + last).map { it to BarLabel.DayNumber }

        step == ChartStep.Day -> {
            val firsts = (1 until last).filter { index ->
                val at = (index + SlotMiddle) / points.size
                points[index].dayOfMonth == 1 && at > DateEdgeRoom && at < 1 - DateEdgeRoom
            }
            (listOf(0) + firsts + last).distinct().map { it to BarLabel.Date }
        }

        step == ChartStep.Month && points.size <= MonthsInYear -> every(BarLabel.MonthName)
        step == ChartStep.Month -> points.indices.filter { points[it].monthValue == 1 }.map { it to BarLabel.Year }
        else -> every(BarLabel.Year)
    }
}
