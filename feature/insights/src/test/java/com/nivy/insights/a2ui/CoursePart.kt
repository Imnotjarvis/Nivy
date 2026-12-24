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
    val eachMonth = A2uiProperty.string("eachMonth", required = true, description = "All that adds up in a month, one placeholder")
    val now = A2uiProperty.nestedObject(
        "now",
        listOf(label, eachMonth),
        description = "As things are. Leave it out when there's nothing to set what's tried against",
        isAdditionalPropertiesAllowed = false,
    )
    val tried = A2uiProperty.nestedObject(
        "tried",
        listOf(label, eachMonth),
        description = "With what the question tries, the whole month again and never the change alone, as " +
            "{calc:saved.avg+set.cut} beside {saved.avg}",
        isAdditionalPropertiesAllowed = false,
    )
    val month = A2uiProperty.string("month", required = true, description = "YYYY-MM, one of the months ahead")
    val amount = A2uiProperty.string("amount", required = true, description = "What it comes to, above zero, one placeholder")
    val way = A2uiProperty.stringEnum("way", listOf("cost", "gain"), defaultValue = "cost")
    val once = A2uiProperty.nestedObject(
        "once",
        listOf(label, month, amount, way),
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
    // What's tried has to be all there: without the one cost it's about, what it comes to would be wrong.
    override fun holds(properties: A2uiComponentProperties, scene: SceneWords): Boolean {
        val courses = listOfNotNull(properties[CourseProps.now], properties[CourseProps.tried])
        val once = properties[CourseProps.once]
        return courses.isNotEmpty() && courses.all { scene.amount(it[CourseProps.eachMonth]) != null } &&
            (once == null || (scene.amount(once[CourseProps.amount]) != null && monthOf(once[CourseProps.month], properties, scene) != null))
    }

    private fun monthsAhead(properties: A2uiComponentProperties) = (properties[CourseProps.months]?.toInt() ?: 12).coerceIn(3, 24)

    private fun firstMonth(scene: SceneWords) = YearMonth.from(scene.payload.today).plusMonths(1)

    // Which of the months ahead [month] is, from 1.
    private fun monthOf(month: String?, properties: A2uiComponentProperties, scene: SceneWords): Int? =
        (1..monthsAhead(properties)).firstOrNull { "${firstMonth(scene).plusMonths(it - 1L)}" == month }

    @Composable
    override fun A2uiComponentScope.Drawn(properties: A2uiComponentProperties, modifier: Modifier) {
        val scene = LocalSceneWords.current
        if (!holds(properties, scene)) return
        val months = monthsAhead(properties)
        val first = firstMonth(scene)
        val now = properties[CourseProps.now]
        val tried = properties[CourseProps.tried]
        val once = properties[CourseProps.once]
        val nowEach = scene.amount(now?.get(CourseProps.eachMonth))
        val triedEach = scene.amount(tried?.get(CourseProps.eachMonth)) ?: nowEach ?: return
        val at = once?.let { monthOf(it[CourseProps.month], properties, scene) }
        // The way it goes is said in a word, not by a sign, which models write in formulas the phone doesn't take.
        val onceAmount = abs(scene.amount(once?.get(CourseProps.amount)) ?: 0.0) * if (once?.get(CourseProps.way) == "gain") 1 else -1
        val asNow = nowEach?.let { List(months + 1) { month -> it * month } }
        val withIt = List(months + 1) { triedEach * it + if (at != null && it >= at) onceAmount else 0.0 }
        Column(modifier.fillMaxWidth()) {
            ComesTo(
                label = "${scene.words(properties[CourseProps.adds])} by ${first.plusMonths(months - 1L).written()}",
                comes = withIt.last(),
                more = asNow?.let { withIt.last() - it.last() },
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
                if (now != null) {
                    LegendDot(Gray, scene.words(now[CourseProps.label]).orEmpty(), mark = LegendMark.Dashed)
                }
            }
        }
    }
}

// What it comes to by the last month, in the size of a page's figure, and against what it would with nothing changed,
// when there's something to set it against.
@Composable
private fun ComesTo(label: String, comes: Double, more: Double?, currency: String) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 8.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium.copy(color = Gray))
        Text(
            text = savedAmount(comes, currency).written,
            style = MaterialTheme.typography.headlineMedium.copy(color = colors.onSurface, fontWeight = FontWeight.Bold),
        )
        if (more == null) return@Column
        val far = savedAmount(abs(more), currency)
        Text(
            text = when {
                far.value == 0.0 -> "The same as with no change"
                more > 0 -> "${far.written} more than with no change"
                else -> "${far.written} less than with no change"
            },
            style = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
        )
    }
}

@Composable
private fun CourseChart(now: List<Double>?, tried: List<Double>, mark: Pair<Int, String>?) {
    val measurer = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.labelSmall.copy(color = ink, fontWeight = FontWeight.Bold)
    Canvas(Modifier.fillMaxWidth().height(CourseHeight)) {
        val high = maxOf(now?.max() ?: 0.0, tried.max(), 1.0)
        val low = minOf(now?.min() ?: 0.0, tried.min(), 0.0)
        val inset = 6.dp.toPx()
        val last = tried.lastIndex
        val words = mark?.let { measurer.measure(it.second, style) }
        // What happens once is named over the chart, clear of its lines.
        val over = if (words == null) 0f else words.size.height + 4.dp.toPx()
        fun place(month: Int, value: Double) = Offset(
            x = inset + month * (size.width - 2 * inset) / last,
            y = over + inset + ((high - value) / (high - low)).toFloat() * (size.height - over - 2 * inset),
        )
        val nowLine = (now ?: tried.map { 0.0 }).mapIndexed(::place)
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
        fun under(line: List<Offset>) = Path().apply {
            moveTo(line.first().x, place(0, 0.0).y)
            line.forEach { lineTo(it.x, it.y) }
            lineTo(line.last().x, place(0, 0.0).y)
            close()
        }
        clipPath(under(triedLine)) { drawPath(under(nowLine), ink.copy(alpha = BothAlpha)) }
        clipPath(overNow) { drawPath(between, Nivy.copy(alpha = MoreAlpha)) }
        clipPath(overNow, ClipOp.Difference) { drawPath(between, ink.copy(alpha = LessAlpha)) }
        if (mark != null && words != null) {
            val x = place(mark.first, 0.0).x
            dashedLine(Gray, Offset(x, 0f), Offset(x, size.height))
            val beside = 8.dp.toPx()
            val fits = x + beside + words.size.width <= size.width
            drawText(words, topLeft = Offset(if (fits) x + beside else (x - beside - words.size.width).coerceAtLeast(0f), 0f))
        }
        if (now != null) plannedLine(nowLine, Gray)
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
