package com.nivy.reports.trends

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.minimalTone
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.design.system.shapes.smoothCorners
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.ui.component.ChartPointRing
import com.nivy.wallet.ui.component.LikelyBandAlpha
import com.nivy.wallet.ui.component.chartLine
import com.nivy.wallet.ui.component.likelyLine
import com.nivy.wallet.ui.component.lineOverArea
import com.nivy.wallet.ui.component.pickedSlot
import com.nivy.wallet.ui.component.pointInRing
import com.nivy.wallet.ui.component.selects
import kotlin.math.sqrt

/**
 * The net worth month by month and, with an [outlook], the months ahead as likely, in a band that
 * 8 runs in 10 stay within. Over the chosen month, when one is, a bubble tells its net worth and how
 * it moved in that month: [bubble] gives its lines, and [bubbleShown] the ones it has while amounts show,
 * whose room it keeps while they're hidden, so the chart stays as it is. With an [onSelect], a tap or a
 * drag across chooses one, from the [first] on.
 */
@Composable
internal fun NetWorthChart(
    values: List<Double>,
    selected: Int?,
    bubble: List<Pair<String, BubbleLine>> = emptyList(),
    bubbleShown: List<Pair<String, BubbleLine>> = bubble,
    onSelect: ((Int) -> Unit)? = null,
    outlook: List<Band>? = null,
    adjusted: List<Double>? = null,
    first: Int = 0,
) {
    val line = Nivy
    val adjustedLine = AdjustedColor
    val highlight = MaterialTheme.colorScheme.surface
    val ring = MaterialTheme.colorScheme.surfaceVariant
    val count = values.size + (outlook?.size ?: 0)
    val select = rememberUpdatedState(onSelect)
    val haptics = LocalHapticFeedback.current
    BoxWithConstraints {
        val lines = bubbleLines(bubble, bubbleShown, highlight, maxWidth)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(maxOf(NetWorthHeight, lines.room + BubbleGap + LinesLeast + ChartPointRing))
                .testTag("trends_net_worth_chart")
                .selects(count, select, haptics, first = first, last = values.lastIndex)
        ) {
            if (values.isEmpty()) return@Canvas
            val top = (lines.room + BubbleGap).toPx()
            val bottom = size.height - ChartPointRing.toPx()
            val all = values + adjusted.orEmpty() + (outlook?.flatMap { listOf(it.low, it.high) } ?: emptyList())
            val margin = (all.max() - all.min()).coerceAtLeast(1.0) * ChartMargin
            val min = all.min() - margin
            val max = all.max() + margin
            val width = size.width / count
            fun x(index: Int) = index * width + width / 2
            fun y(value: Double) = top + ((max - value) / (max - min)).toFloat() * (bottom - top)

            if (selected != null) pickedSlot(selected, count, highlight)
            // Under the net worth's line, which it starts from.
            if (adjusted != null && adjusted.size > 1) {
                chartLine(adjusted.indices.map { Offset(x(it), y(adjusted[it])) }, adjustedLine, AdjustedWidth)
            }
            if (values.size > 1) {
                lineOverArea(values.indices.map { Offset(x(it), y(values[it])) }, line, bottom)
            }
            if (outlook != null && outlook.isNotEmpty()) {
                val last = values.lastIndex
                val band = Path().apply {
                    moveTo(x(last), y(values.last()))
                    outlook.forEachIndexed { index, month -> lineTo(x(values.size + index), y(month.high)) }
                    for (index in outlook.indices.reversed()) lineTo(x(values.size + index), y(outlook[index].low))
                    close()
                }
                drawPath(band, line.copy(alpha = LikelyBandAlpha))
                val likely = listOf(Offset(x(last), y(values.last()))) +
                    outlook.mapIndexed { index, month -> Offset(x(values.size + index), y(month.likely)) }
                likelyLine(likely, line)
                drawCircle(line, SmallPoint.toPx(), likely.last())
            }
            values.forEachIndexed { index, value ->
                if (index != selected) drawCircle(line, SmallPoint.toPx(), Offset(x(index), y(value)))
            }
            if (selected != null) {
                val point = Offset(x(selected), y(values[selected]))
                drawLine(
                    line.copy(alpha = GuideAlpha),
                    Offset(point.x, (lines.height + GuideGap).toPx()),
                    Offset(point.x, bottom),
                    GuideWidth.toPx()
                )
                pointInRing(point, line, ring)
                bubble(lines.texts, point.x, highlight)
            }
        }
    }
}

/**
 * The net worth adjusted for inflation: in the text's color beside the net worth's accent, as it's
 * neither money in nor upcoming; in minimal colors a gray.
 */
internal val AdjustedColor: Color
    @Composable @ReadOnlyComposable
    get() = if (ColorMode.minimal) minimalTone(2) else MaterialTheme.colorScheme.onSurface

/**
 * What a line of the net worth chart's bubble tells: the month, the amount, a gain or a loss, or a change
 * that doesn't say which it is.
 */
internal enum class BubbleLine { Label, Amount, Gain, Loss, Change }

// The bubble's lines as they're drawn, how tall it is with them, and the [room] it has: as tall as it is
// with amounts shown, so that the chart stays as it is while they're hidden.
private class BubbleLines(val texts: List<TextLayoutResult>, val height: Dp, val room: Dp)

// [bubble]'s lines, to be drawn on [block], with the room of [shown], as it is with amounts shown. One wider
// than the chart, which is [width] wide, wraps, as in larger text on a narrow phone.
@Composable
private fun bubbleLines(
    bubble: List<Pair<String, BubbleLine>>,
    shown: List<Pair<String, BubbleLine>>,
    block: Color,
    width: Dp,
): BubbleLines {
    val measurer = rememberTextMeasurer()
    val styles = mapOf(
        BubbleLine.Label to MaterialTheme.typography.labelSmall.copy(color = Gray),
        BubbleLine.Amount to MaterialTheme.typography.labelMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold,
        ),
        BubbleLine.Gain to MaterialTheme.typography.labelSmall.copy(
            color = incomeGreen(block),
            fontWeight = FontWeight.Bold,
        ),
        BubbleLine.Loss to MaterialTheme.typography.labelSmall.copy(
            color = expenseRed(block),
            fontWeight = FontWeight.Bold,
        ),
        BubbleLine.Change to MaterialTheme.typography.labelSmall.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
        ),
    )
    return with(LocalDensity.current) {
        val textWidth = (width - maxOf(BubblePaddingX, AppCornerRadius.value / 2) * 2).roundToPx().coerceAtLeast(0)
        fun measured(lines: List<Pair<String, BubbleLine>>) = lines.map { (text, kind) ->
            measurer.measure(text, styles.getValue(kind), constraints = Constraints(maxWidth = textWidth))
        }
        fun heightOf(texts: List<TextLayoutResult>) = texts.sumOf { it.size.height }.toDp() + BubblePaddingY * 2
        val texts = measured(bubble)
        val height = heightOf(texts)
        BubbleLines(texts, height, room = maxOf(height, heightOf(measured(shown))))
    }
}

// The bubble over the chart, centered on [x] and kept inside it: [texts], one under the other,
// with the blocks' corners, as round as its height allows. Beside its text it leaves 16 dp, or half
// its corners' radius when that's more, so that their curve keeps clear of the text.
private fun DrawScope.bubble(texts: List<TextLayoutResult>, x: Float, color: Color) {
    if (texts.isEmpty()) return
    val paddingY = BubblePaddingY.toPx()
    val height = texts.sumOf { it.size.height } + 2 * paddingY
    val radius = minOf(AppCornerRadius.value.toPx(), height / 2)
    val paddingX = maxOf(BubblePaddingX.toPx(), radius / 2)
    val width = texts.maxOf { it.size.width } + 2 * paddingX
    val left = (x - width / 2).coerceIn(0f, (size.width - width).coerceAtLeast(0f))
    val block = smoothCorners(AppCornerRadius.value).createOutline(Size(width, height), layoutDirection, this)
    translate(left) { drawOutline(block, color) }
    var top = paddingY
    texts.forEach { text ->
        drawText(text, topLeft = Offset(left + paddingX, top))
        top += text.size.height
    }
}

/**
 * What's spent on average on each weekday (a row each, labeled by [rows]) in each part of the day
 * (a column each, labeled by [columns]): a dot each, larger and darker for more. [strongRow] is
 * the busiest weekday's. Where two columns' names have no room beside each other, as in larger text,
 * every other one is a line lower, so that each stays whole.
 */
@Composable
internal fun PunchCard(cells: List<List<Double>>, rows: List<String>, columns: List<String>, strongRow: Int) {
    // Money out, in the text's color: red means over or below zero.
    val color = MaterialTheme.colorScheme.onSurface
    val measurer = rememberTextMeasurer()
    val label = MaterialTheme.typography.labelSmall.copy(color = Gray)
    val strong = MaterialTheme.typography.labelSmall.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.ExtraBold,
    )
    val columnTexts = columns.map { measurer.measure(it, label) }
    val rowTexts = rows.mapIndexed { index, row -> measurer.measure(row, if (index == strongRow) strong else label) }
    val nameHeight = columnTexts.maxOfOrNull { it.size.height } ?: 0
    val gap = with(LocalDensity.current) { LabelGap.toPx() }
    val left = (rowTexts.maxOfOrNull { it.size.width } ?: 0) + gap
    BoxWithConstraints {
        val cellWidth = (constraints.maxWidth - left) / columns.size
        // Each name over the middle of its column, and inside the chart.
        val starts = columnTexts.mapIndexed { column, text ->
            (left + column * cellWidth + (cellWidth - text.size.width) / 2)
                .coerceAtMost((constraints.maxWidth - text.size.width).toFloat())
        }
        val beside = (1..columnTexts.lastIndex).all { column ->
            starts[column - 1] + columnTexts[column - 1].size.width + gap <= starts[column]
        }
        val lower = if (beside) 0 else nameHeight
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(PunchHeight + with(LocalDensity.current) { lower.toDp() })
                .testTag("trends_punch_card")
        ) {
            val top = nameHeight + lower + gap
            val cellHeight = (size.height - top) / rows.size
            val max = cells.maxOf { it.max() }.takeIf { it > 0 } ?: 1.0
            val radius = minOf(cellWidth, cellHeight) / 2 - DotInset.toPx()
            columnTexts.forEachIndexed { column, text ->
                drawText(text, topLeft = Offset(starts[column], if (column % 2 == 0) 0f else lower.toFloat()))
            }
            rowTexts.forEachIndexed { row, text ->
                drawText(text, topLeft = Offset(0f, top + row * cellHeight + (cellHeight - text.size.height) / 2))
                cells[row].forEachIndexed { column, amount ->
                    if (amount <= 0) return@forEachIndexed
                    val share = (amount / max).toFloat()
                    drawCircle(
                        color.copy(alpha = MinDotAlpha + (1 - MinDotAlpha) * share),
                        radius * sqrt(share),
                        Offset(left + column * cellWidth + cellWidth / 2, top + row * cellHeight + cellHeight / 2),
                    )
                }
            }
        }
    }
}

/**
 * The days of the last weeks, a column a week and Monday on top, each shaded by what was spent:
 * [shades] from none to the most; the day that cost the most outlined. The weeks fill the width,
 * their days no larger than [MaxCell].
 */
@Composable
internal fun CalendarGrid(calendar: SpendingCalendar, shades: List<Color>) {
    val outline = MaterialTheme.colorScheme.onSurface
    val weeks = (calendar.amounts.size + DaysInWeek - 1) / DaysInWeek
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cell = minOf((maxWidth - CellGap * (weeks - 1)) / weeks, MaxCell)
        Canvas(
            modifier = Modifier
                .width(cell * weeks + CellGap * (weeks - 1))
                .height(cell * DaysInWeek + CellGap * (DaysInWeek - 1))
                .testTag("trends_spending_calendar")
        ) {
            val side = cell.toPx()
            val gap = CellGap.toPx()
            val radius = CornerRadius(CellRadius.toPx())
            calendar.amounts.forEachIndexed { index, amount ->
                if (amount == null) return@forEachIndexed
                val topLeft = Offset((index / DaysInWeek) * (side + gap), (index % DaysInWeek) * (side + gap))
                drawRoundRect(shades[calendarLevel(amount, calendar.levels)], topLeft, Size(side, side), radius)
                if (calendar.top?.day == calendar.start.plusDays(index.toLong())) {
                    drawRoundRect(outline, topLeft, Size(side, side), radius, style = Stroke(OutlineWidth.toPx()))
                }
            }
        }
    }
}

private const val ChartMargin = 0.1
internal const val Headroom = 1.08
private const val GuideAlpha = 0.5f
internal const val BandAlpha = 0.9f
private const val MinDotAlpha = 0.3f
private val NetWorthHeight = 210.dp

// What the net worth chart's lines keep at least under its bubble, which is taller in larger text.
private val LinesLeast = 60.dp
internal val AreaHeight = 140.dp
private val PunchHeight = 200.dp
private val MaxCell = 20.dp
private val AdjustedWidth = 2.dp
private val GuideWidth = 1.dp
private val SmallPoint = 3.dp
private val BubblePaddingX = 16.dp
private val BubblePaddingY = 12.dp
private val BubbleGap = 12.dp
private val GuideGap = 4.dp
private val LabelGap = 8.dp
private val DotInset = 2.dp
private val CellGap = 3.dp
private val CellRadius = 3.dp
private val OutlineWidth = 1.5.dp
