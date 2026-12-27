package com.nivy.insights.scene.draw

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.domain.usecase.insights.cents
import com.nivy.insights.answer.savedAmount
import com.nivy.insights.scene.ScenePart.Course
import com.nivy.insights.shownAmount
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.ChartPoint
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendMark
import com.nivy.wallet.ui.component.chartLine
import com.nivy.wallet.ui.component.dashedLine
import com.nivy.wallet.ui.component.lineOverArea
import com.nivy.wallet.ui.component.monthYear
import com.nivy.wallet.ui.component.plannedLine
import com.nivy.wallet.ui.component.pointLabel
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.AppNumberFormat
import com.nivy.wallet.utils.formatAlways
import java.time.YearMonth
import kotlin.math.abs

/**
 * How an amount adds up over the months ahead, as things are and with what the question tries, the difference
 * between the two filled: in the accent where it's more, in grey where it's less. Over the chart is what it comes
 * to by the last month, and how that differs from things as they are; where something happens once, it's named
 * at the top, over its month. While the app hides amounts, the chart keeps its shape.
 */
@Composable
internal fun CourseChart(course: Course, currency: String) {
    val lines = remember(course) { course.lines() }
    val last = monthYear(course.first.plusMonths(course.months - 1L))
    Column(Modifier.fillMaxWidth()) {
        ComesTo(stringResource(R.string.insights_adds_up_by, course.adds, last), lines, currency)
        Spacer(Modifier.height(16.dp))
        Lines(lines, course.once, currency, said = said(course, lines, last, currency))
        Months(course.first, course.months)
        Spacer(Modifier.height(12.dp))
        FlowRow(
            modifier = Modifier.padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LegendDot(Nivy, lines.mainName, mark = LegendMark.Line)
            lines.nowName?.let { LegendDot(Gray, it, mark = LegendMark.Dashed) }
        }
    }
}

// What it comes to by the last month, as big as a page's figure, and how much more or less that is than with
// nothing changed.
@Composable
private fun ComesTo(label: String, lines: CourseLines, currency: String) {
    val type = MaterialTheme.typography
    Column(
        Modifier
            .padding(horizontal = 8.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(label, style = type.labelMedium.copy(color = Gray))
        BoxWithConstraints {
            val inFull = savedAmount(lines.main.last(), currency).written
            val style = fittingStyle(listOf(inFull), constraints.maxWidth, type.headlineMedium)
            BigFigure(shownAmount(lines.main.last(), currency), style)
        }
        lines.more?.let { more ->
            val far = shownAmount(abs(more), currency).codeMayWrap()
            Text(
                text = when {
                    cents(more) == 0.0 -> stringResource(R.string.insights_same_as_no_change)
                    more > 0 -> stringResource(R.string.insights_more_than_no_change, far)
                    else -> stringResource(R.string.insights_less_than_no_change, far)
                },
                style = rowStyle(),
            )
        }
    }
}

@Composable
private fun Lines(lines: CourseLines, once: Course.Once?, currency: String, said: String) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val hidden = AmountPrivacy.hidden
    val ink = MaterialTheme.colorScheme.onSurface
    val colors = CourseColors(line = Nivy, now = Gray, ink = ink)
    val style = MaterialTheme.typography.labelSmall.copy(color = ink, fontWeight = FontWeight.Bold)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = constraints.maxWidth
        val name = remember(once, currency, AppNumberFormat.chosen, style, width, density, hidden) {
            once?.let {
                val room = Constraints(maxWidth = width)
                fun measured(words: String) = measurer.measure(words, style, constraints = room)
                val inFull = measured("${it.label}, ${it.amount.formatAlways(currency)}")
                OnceName(it.month, words = if (hidden) measured(it.label) else inFull, room = inFull)
            }
        }
        // What happens once is named over the lines, clear of them.
        val over = with(density) { if (name == null) 0f else name.room.size.height + OnceGap.toPx() }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(LinesHeight + with(density) { over.toDp() })
                .semantics { contentDescription = said },
        ) {
            drawCourse(lines, name, over, colors)
        }
    }
}

// The month something happens in once, and its name as it's drawn: the [room] it takes is as with its amount.
private class OnceName(val month: Int, val words: TextLayoutResult, val room: TextLayoutResult)

private class CourseColors(val line: Color, val now: Color, val ink: Color)

private fun DrawScope.drawCourse(lines: CourseLines, once: OnceName?, over: Float, colors: CourseColors) {
    val (high, low) = lines.high to lines.low
    val inset = PointRoom.toPx()
    fun place(month: Int, value: Double) = Offset(
        x = inset + month * (size.width - 2 * inset) / lines.main.lastIndex,
        y = over + inset + ((high - value) / (high - low)).toFloat() * (size.height - over - 2 * inset),
    )
    val zero = place(0, 0.0).y
    val main = lines.main.mapIndexed(::place)
    val now = lines.asNow?.mapIndexed(::place)
    drawLine(colors.now, Offset(0f, zero), Offset(size.width, zero), 1.dp.toPx())
    if (now != null) fillBetween(main, now, zero, colors)
    if (once != null) drawOnce(once, place(once.month, 0.0).x, colors.now)
    if (now != null) {
        plannedLine(now, colors.now)
        chartLine(main, colors.line)
    } else {
        lineOverArea(main, colors.line, bottom = zero)
    }
    drawCircle(colors.line, ChartPoint.toPx(), main.last())
}

// What both lines come to is in grey, as light as can be; what the main one has over the other in the accent,
// and what it has less, in a darker grey.
private fun DrawScope.fillBetween(main: List<Offset>, now: List<Offset>, zero: Float, colors: CourseColors) {
    clipPath(main.closedAt(zero)) { drawPath(now.closedAt(zero), colors.ink.copy(alpha = BothAlpha)) }
    val between = (now + main.asReversed()).closed()
    val overNow = now.closedAt(0f)
    clipPath(overNow) { drawPath(between, colors.line.copy(alpha = MoreAlpha)) }
    clipPath(overNow, ClipOp.Difference) { drawPath(between, colors.ink.copy(alpha = LessAlpha)) }
}

// The month it happens in, a dashed line at [x], its name beside it at the top: on the side that has room for it
// or, where neither has, over the line, which then starts under it.
private fun DrawScope.drawOnce(once: OnceName, x: Float, color: Color) {
    val beside = 8.dp.toPx()
    val room = once.room.size.width
    val left = when {
        x + beside + room <= size.width -> x + beside
        x - beside - room >= 0f -> x - beside - once.words.size.width
        else -> null
    }
    val top = if (left == null) once.room.size.height + OnceGap.toPx() else 0f
    dashedLine(color, Offset(x, top), Offset(x, size.height))
    drawText(once.words, topLeft = Offset(left ?: (x - room / 2f).coerceIn(0f, size.width - room), 0f))
}

// What's between this line and the height [y].
private fun List<Offset>.closedAt(y: Float): Path = (listOf(Offset(first().x, y)) + this + Offset(last().x, y)).closed()

private fun List<Offset>.closed(): Path = Path().also { path ->
    forEachIndexed { index, at -> if (index == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y) }
    path.close()
}

// The months under the chart, from now to the last, each under its place on the lines, as many as have room.
@Composable
private fun Months(first: YearMonth, months: Int) {
    val measurer = rememberTextMeasurer()
    val gap = with(LocalDensity.current) { MonthsGap.roundToPx() }
    val style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal)
    val now = stringResource(R.string.insights_now)
    val names = (1..months).map { pointLabel(first.plusMonths(it - 1L).atDay(1), ChartStep.Month, spansYears = false) }
    BoxWithConstraints(Modifier.padding(horizontal = PointRoom)) {
        val width = constraints.maxWidth
        val every = remember(names, now, width, style) {
            val widest = (names + now).maxOf { measurer.measure(it, style).size.width }
            namedEvery(months) { every -> width * every / months >= widest + gap }
        }
        AxisLabels(listOf(0f to now) + namedMonths(months, every).map { it.toFloat() / months to names[it - 1] })
    }
}

// What TalkBack reads of the chart: what each line comes to, and what happens once.
@Composable
@ReadOnlyComposable
private fun said(course: Course, lines: CourseLines, last: String, currency: String): String = listOfNotNull(
    stringResource(R.string.insights_line_comes_to, lines.mainName, shownAmount(lines.main.last(), currency), last),
    lines.asNow?.let {
        stringResource(R.string.insights_line_comes_to, lines.nowName.orEmpty(), shownAmount(it.last(), currency), last)
    },
    course.once?.let {
        val amount = shownAmount(it.amount, currency)
        when (it.month) {
            0 -> stringResource(R.string.insights_now_amount, "${it.label}: $amount")
            else -> stringResource(R.string.insights_once_in, it.label, amount, monthYear(course.monthOf(it)))
        }
    },
).joinToString(". ")

// The month something happens in, of those ahead.
private fun Course.monthOf(once: Course.Once): YearMonth = first.plusMonths(once.month - 1L)

private val LinesHeight = 184.dp

// The room the lines leave at the chart's edges, for the point at their end.
private val PointRoom = 6.dp

// How far under what happens once the lines may start, and how far apart two months' names are at least.
private val OnceGap = 4.dp
private val MonthsGap = 8.dp

private const val BothAlpha = 0.08f
private const val MoreAlpha = 0.45f
private const val LessAlpha = 0.24f
