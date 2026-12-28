package com.nivy.simulator

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendMark
import com.nivy.wallet.ui.component.LikelyBandAlpha
import com.nivy.wallet.ui.component.MonthLabels
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.approxAmount
import com.nivy.wallet.ui.component.chartLine
import com.nivy.wallet.ui.component.dashedLine
import com.nivy.wallet.ui.component.monthName
import com.nivy.wallet.ui.component.monthYear
import com.nivy.wallet.ui.component.pointInRing
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.unbroken
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The savings month by month with the simulation, likely and the band 8 runs in 10 stay within,
 * and without it when it counts; the lowest point, then a row each for how low a busier month
 * takes them and where they end without it, and when they're back where they start.
 */
@Composable
internal fun SavingsPanel(
    projection: Projection,
    planned: Boolean,
    start: Double,
    guide: Pair<Int, String>?,
    currency: String,
) {
    val savings = projection.savings
    val months = projection.months
    val years = months.size / MonthsPerYear
    ChartPanel(
        title = pluralStringResource(R.plurals.simulator_savings_over, years, years),
        legend = { SavingsLegend(without = planned) },
    ) {
        SavingsChart(
            with = savings.with,
            without = savings.without.takeIf { planned },
            lowest = months.indexOfFirst { it.month == savings.lowest.month }.coerceAtLeast(0),
            guide = guide,
        )
        MonthLabels(monthAxis(months.map { it.month }), months.size, selected = null)
        SavingsNotes(
            lowest = lowestText(savings.lowest.likely, savings.lowest.month, currency),
            rows = listOfNotNull(
                busierRow(projection, currency),
                if (planned) withoutRow(projection, currency) else null,
            ),
            back = savings.backBy?.let { backByText(start, it, currency) },
        )
    }
}

/** The legend of the savings with the simulation and, where the chart has them, [without] it. */
@Composable
internal fun SavingsLegend(without: Boolean) {
    LegendDot(Nivy, stringResource(R.string.simulator_with_it), mark = LegendMark.Line)
    if (without) {
        Spacer(Modifier.width(12.dp))
        LegendDot(Gray, stringResource(R.string.simulator_without), mark = LegendMark.Dashed)
    }
}

/**
 * What the savings' chart comes to: their [lowest] point, the finding, the [rows] under it, and when
 * they're [back] where they start, if they are.
 */
@Composable
internal fun SavingsNotes(lowest: String, rows: List<SavingsRowText>, back: String?) {
    Spacer(Modifier.height(16.dp))
    PanelNote(lowest)
    rows.forEach { row ->
        Spacer(Modifier.height(12.dp))
        SavingsRow(row)
    }
    if (back != null) {
        Spacer(Modifier.height(12.dp))
        PanelNote(text = back, fontWeight = FontWeight.Normal)
    }
}

/** The lowest the savings go: about [likely], in [month]. */
@Composable
@ReadOnlyComposable
internal fun lowestText(likely: Double, month: YearMonth, currency: String): String =
    stringResource(R.string.simulator_lowest, approxAmount(likely), currency, monthYear(month))

/** The [month] the savings are back at what they [start] from. */
@Composable
@ReadOnlyComposable
internal fun backByText(start: Double, month: YearMonth, currency: String): String =
    stringResource(R.string.simulator_back_by, approxAmount(start), currency, monthYear(month))

/** A row under the savings' headline: its [name], its [figure] at the end, and a [note] under the name. */
@Immutable
internal data class SavingsRowText(val name: String, val figure: String, val note: String? = null)

// The name and the figure in the text's color, a long name wrapping rather than cut; the note grey.
@Composable
private fun SavingsRow(row: SavingsRowText) {
    Row(modifier = Modifier.padding(horizontal = 8.dp)) {
        Text(
            modifier = Modifier.weight(1f),
            text = row.name,
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = row.figure,
            maxLines = 1,
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        )
    }
    row.note?.let {
        Spacer(Modifier.height(4.dp))
        ContextNote(it)
    }
}

/**
 * How low a busier month takes the savings and, while they stay above zero, how many months of
 * spending that is, the most months' spending with the simulation; not while that would tell one of them.
 */
@Composable
@ReadOnlyComposable
internal fun busierRow(projection: Projection, currency: String): SavingsRowText {
    val most = projection.most.month
    return busierRow(projection.savings.lowest.low, spending = most.usual.spending + most.spent, currency = currency)
}

/** The same row for savings as [low] as that, with [spending] going out most months. */
@Composable
@ReadOnlyComposable
internal fun busierRow(low: Double, spending: Double, currency: String): SavingsRowText {
    val months = if (low > 0 && spending > 0 && !hidesHints) (low / spending).roundToInt() else null
    return SavingsRowText(
        name = stringResource(R.string.simulator_busier_month),
        figure = "${approxAmount(low)} $currency",
        note = when {
            months == null -> null
            months < 1 -> stringResource(R.string.simulator_less_than_a_month)
            else -> pluralStringResource(R.plurals.simulator_months_of_spending, months, months)
        },
    )
}

/**
 * Where the savings end without the simulation, by the last month, and how much more or less that is:
 * what the simulation takes from the months or adds to them, not how far it is from the likely end, which
 * moves with each day's draws.
 */
@Composable
@ReadOnlyComposable
internal fun withoutRow(projection: Projection, currency: String): SavingsRowText = withoutRow(
    without = projection.savings.without.last(),
    more = projection.months.sumOf { it.spent - it.received },
    last = projection.months.last().month,
    currency = currency,
)

/** The same row for savings that end the [last] month at [without]: [more] than with the simulation, or less. */
@Composable
@ReadOnlyComposable
internal fun withoutRow(without: Double, more: Double, last: YearMonth, currency: String): SavingsRowText =
    SavingsRowText(
        // The month short, "Nov 2027", for the name to keep to a line beside the figure; on a
        // narrow phone it wraps before "by", not inside the date.
        name = stringResource(
            R.string.simulator_without_it_by,
            stringResource(R.string.trends_month_year, monthName(last).take(ShortMonth), last.year).unbroken(),
        ),
        figure = "${approxAmount(without)} $currency",
        note = stringResource(
            if (more >= 0) R.string.simulator_more_without_it else R.string.simulator_less_without_it,
            approxAmount(abs(more)),
            currency,
        ),
    )

/**
 * The savings a month's end each: [with] the simulation, likely and in their band, the [lowest] of them, by
 * its index, marked with its amount, or with the mark alone while amounts are hidden, and, where there
 * are, [without] it. The [guide] is a month to point out, by its index, and its label.
 */
@Composable
internal fun SavingsChart(
    with: List<Band>,
    without: List<Double>?,
    lowest: Int,
    guide: Pair<Int, String>? = null,
) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val measurer = rememberTextMeasurer()
    val pointStyle = MaterialTheme.typography.labelSmall.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.ExtraBold,
    )
    val guideStyle = MaterialTheme.typography.labelSmall.copy(color = Gray)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
    ) {
        val count = with.size
        val values = with.flatMap { listOf(it.low, it.high) } + without.orEmpty()
        val top = values.max()
        val bottom = values.min()
        val pad = ((top - bottom) * ChartPadding).takeIf { it > 0 } ?: 1.0
        val min = bottom - pad
        val max = top + pad
        val slot = size.width / count
        fun x(index: Int) = (index + 0.5f) * slot
        // Room under the lines for the lowest point's label.
        val plot = size.height - LowestLabelRoom.toPx()
        fun y(value: Double) = plot - ((value - min) / (max - min)).toFloat() * plot
        guide?.let { (index, label) ->
            dashedLine(Gray, Offset(x(index), 0f), Offset(x(index), size.height))
            val text = measurer.measure(label, guideStyle)
            val left = x(index) + 6.dp.toPx()
            // Beside the line, or before it when it doesn't fit after.
            val fits = left + text.size.width <= size.width
            drawText(text, topLeft = Offset(if (fits) left else x(index) - 6.dp.toPx() - text.size.width, 0f))
        }
        val band = Path().apply {
            moveTo(x(0), y(with[0].high))
            for (index in 1 until count) lineTo(x(index), y(with[index].high))
            for (index in count - 1 downTo 0) lineTo(x(index), y(with[index].low))
            close()
        }
        drawPath(band, Nivy.copy(alpha = LikelyBandAlpha))
        if (without != null) {
            val line = Path().apply {
                moveTo(x(0), y(without[0]))
                for (index in 1 until count) lineTo(x(index), y(without[index]))
            }
            drawPath(
                line,
                Gray,
                style = Stroke(
                    2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())),
                ),
            )
        }
        chartLine(with.indices.map { Offset(x(it), y(with[it].likely)) }, Nivy)
        val point = Offset(x(lowest), y(with[lowest].likely))
        pointInRing(point, Nivy, panel)
        if (AmountPrivacy.hidden) return@Canvas
        val text = measurer.measure(approxAmount(with[lowest].likely), pointStyle)
        val below = point.y + 10.dp.toPx()
        drawText(
            text,
            topLeft = Offset(
                (point.x - text.size.width / 2f).coerceIn(0f, size.width - text.size.width),
                if (below + text.size.height > size.height) point.y - 10.dp.toPx() - text.size.height else below,
            ),
        )
    }
}

private const val ChartPadding = 0.1
private const val ShortMonth = 3
private val LowestLabelRoom = 20.dp
