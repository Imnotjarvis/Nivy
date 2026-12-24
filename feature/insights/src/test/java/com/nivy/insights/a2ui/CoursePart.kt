package com.nivy.insights.a2ui

import androidx.a2ui.compose.runtime.A2uiComponentProperties
import androidx.a2ui.compose.runtime.A2uiComponentScope
import androidx.a2ui.compose.runtime.A2uiProperty
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.insights.answer.savedAmount
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendMark
import com.nivy.wallet.ui.component.chartLine
import com.nivy.wallet.ui.component.dashedLine
import com.nivy.wallet.ui.component.plannedLine
import com.nivy.wallet.utils.formatAlways
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private object CourseProps {
    val adds = A2uiProperty.string("adds", required = true, description = "What adds up, as Saved")
    val months = A2uiProperty.number("months", required = true, description = "How many months ahead, 3 to 24")
    val label = A2uiProperty.string("label", required = true, description = "1 to 4 words")
    val eachMonth = A2uiProperty.string("eachMonth", required = true, description = "What it adds a month, one placeholder")
    val now = A2uiProperty.nestedObject(
        "now",
        listOf(label, eachMonth),
        required = true,
        description = "As things are",
        isAdditionalPropertiesAllowed = false,
    )
    val tried = A2uiProperty.nestedObject(
        "tried",
        listOf(label, eachMonth),
        description = "With what the question tries, which may read a Slider",
        isAdditionalPropertiesAllowed = false,
    )
    val month = A2uiProperty.string("month", required = true, description = "YYYY-MM, one of the months ahead")
    val amount = A2uiProperty.string("amount", required = true, description = "What it adds once, below zero for a cost")
    val once = A2uiProperty.nestedObject(
        "once",
        listOf(label, month, amount),
        description = "Something that happens once, in the tried course",
        isAdditionalPropertiesAllowed = false,
    )
}

/**
 * How an amount adds up over the months ahead, as things are and with what the question tries, the
 * difference between the two filled: what it comes to in figures over the chart, all worked out on the
 * phone, so that both follow a slider as it moves.
 */
internal object CoursePart : Part(
    name = "Course",
    description = "How an amount adds up over the months ahead, as things are and with what the question tries, the " +
        "difference filled. Nivy writes what both come to over it: never write that again. For what if.",
    properties = with(CourseProps) { listOf(adds, months, now, tried, once) },
) {
    @Composable
    override fun A2uiComponentScope.Drawn(properties: A2uiComponentProperties, modifier: Modifier) {
        val scene = LocalSceneWords.current
        val months = (properties[CourseProps.months]?.toInt() ?: 12).coerceIn(3, 24)
        val first = YearMonth.from(scene.payload.today).plusMonths(1)
        val now = properties[CourseProps.now] ?: return
        val tried = properties[CourseProps.tried]
        val once = properties[CourseProps.once]
        val nowEach = scene.amount(now[CourseProps.eachMonth]) ?: return
        val triedEach = scene.amount(tried?.get(CourseProps.eachMonth)) ?: nowEach
        val at = once?.get(CourseProps.month)?.let { month -> (1..months).firstOrNull { "${first.plusMonths(it - 1L)}" == month } }
        val onceAmount = if (at == null) 0.0 else scene.amount(once[CourseProps.amount]) ?: 0.0
        val asNow = List(months + 1) { nowEach * it }
        val withIt = List(months + 1) { triedEach * it + if (at != null && it >= at) onceAmount else 0.0 }
        Column(modifier.fillMaxWidth()) {
            ComesTo(
                label = "${scene.words(properties[CourseProps.adds])} by ${first.plusMonths(months - 1L).written()}",
                comes = withIt.last(),
                more = withIt.last() - asNow.last(),
                currency = scene.currency,
            )
            Spacer(Modifier.height(16.dp))
            CourseChart(
                now = asNow,
                tried = withIt,
                mark = at?.let { it to "${scene.words(once[CourseProps.label])}, ${onceAmount.formatAlways(scene.currency)}" },
            )
            AxisLabels(axis(months, first))
            Spacer(Modifier.height(12.dp))
            FlowRow(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (tried != null) {
                    LegendDot(Nivy, scene.words(tried[CourseProps.label]).orEmpty(), mark = LegendMark.Line)
                }
                LegendDot(Gray, scene.words(now[CourseProps.label]).orEmpty(), mark = LegendMark.Dashed)
            }
        }
    }
}

// What it comes to by the last month, in the size of a page's figure, and against how things are now.
@Composable
private fun ComesTo(label: String, comes: Double, more: Double, currency: String) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 8.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium.copy(color = Gray))
        Text(
            text = savedAmount(comes, currency).written,
            style = MaterialTheme.typography.headlineMedium.copy(color = colors.onSurface, fontWeight = FontWeight.Bold),
        )
        val far = savedAmount(abs(more), currency)
        Text(
            text = when {
                far.value == 0.0 -> "The same as now"
                more > 0 -> "${far.written} more than now"
                else -> "${far.written} less than now"
            },
            style = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
        )
    }
}

@Composable
private fun CourseChart(now: List<Double>, tried: List<Double>, mark: Pair<Int, String>?) {
    val measurer = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.labelSmall.copy(color = ink, fontWeight = FontWeight.Bold)
    Canvas(Modifier.fillMaxWidth().height(CourseHeight)) {
        val high = maxOf(now.max(), tried.max(), 1.0)
        val low = minOf(now.min(), tried.min(), 0.0)
        val inset = 6.dp.toPx()
        val last = now.lastIndex
        fun place(month: Int, value: Double) = Offset(
            x = inset + month * (size.width - 2 * inset) / last,
            y = inset + ((high - value) / (high - low)).toFloat() * (size.height - 2 * inset),
        )
        val nowLine = now.mapIndexed(::place)
        val triedLine = tried.mapIndexed(::place)
        drawLine(Gray, Offset(0f, place(0, 0.0).y), Offset(size.width, place(0, 0.0).y), 1.dp.toPx())
        // The difference between the two: in the accent where there's more than now, in grey where there's less.
        val between = Path().apply {
            nowLine.forEachIndexed { i, at -> if (i == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y) }
            triedLine.reversed().forEach { lineTo(it.x, it.y) }
            close()
        }
        val overNow = Path().apply {
            nowLine.forEachIndexed { i, at -> if (i == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y) }
            lineTo(nowLine.last().x, 0f)
            lineTo(nowLine.first().x, 0f)
            close()
        }
        val underBoth = Path().apply {
            moveTo(nowLine.first().x, place(0, 0.0).y)
            nowLine.indices.forEach { i -> lineTo(nowLine[i].x, maxOf(nowLine[i].y, triedLine[i].y)) }
            lineTo(nowLine.last().x, place(0, 0.0).y)
            close()
        }
        drawPath(underBoth, ink.copy(alpha = BothAlpha))
        clipPath(overNow) { drawPath(between, Nivy.copy(alpha = MoreAlpha)) }
        clipPath(overNow, ClipOp.Difference) { drawPath(between, ink.copy(alpha = LessAlpha)) }
        if (mark != null) {
            val (month, words) = mark
            val x = place(month, 0.0).x
            dashedLine(Gray, Offset(x, 0f), Offset(x, size.height))
            val text = measurer.measure(words, style)
            // Clear of the lines: over them early on, under them later.
            val early = month <= last / 2
            val left = if (early) x + 8.dp.toPx() else x - text.size.width - 8.dp.toPx()
            drawText(text, topLeft = Offset(left.coerceIn(0f, size.width - text.size.width), if (early) 0f else size.height - text.size.height - 8.dp.toPx()))
        }
        plannedLine(nowLine, Gray)
        chartLine(triedLine, Nivy)
        drawCircle(Nivy, 4.5.dp.toPx(), triedLine.last())
    }
}

// Now, then a month in three, or in six over more than a year, the last one always.
private fun axis(months: Int, first: YearMonth): List<Pair<Float, String>> {
    val every = if (months > 12) 6 else if (months > 6) 3 else 1
    return listOf(0f to "Now") + (1..months).filter { it == months || (it % every == 0 && months - it >= every) }
        .map { it.toFloat() / months to first.plusMonths(it - 1L).format(ShortMonth) }
}

private fun YearMonth.written(): String = format(LongMonth)

private val ShortMonth = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
private val LongMonth = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private val CourseHeight = 184.dp
private const val BothAlpha = 0.08f
private const val MoreAlpha = 0.45f
private const val LessAlpha = 0.24f
