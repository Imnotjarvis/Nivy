package com.nivy.simulator

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LikelyBandAlpha
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.approxAmount
import com.nivy.wallet.ui.component.chartLine
import com.nivy.wallet.ui.component.pointInRing
import com.nivy.wallet.utils.formatAmount
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The savings month by month with the simulation, likely and the band 8 runs in 10 stay within,
 * and without it when it counts; the lowest point, how low a busier month takes them, and where
 * they end without it, or when they're back where they start.
 */
@Composable
internal fun SavingsPanel(
    projection: Projection,
    planned: Boolean,
    now: Double,
    start: Double,
    guide: Pair<Int, String>?,
    currency: String,
) {
    val savings = projection.savings
    val months = projection.months
    val years = months.size / MonthsPerYear
    ChartPanel(
        title = pluralStringResource(R.plurals.simulator_savings_over, years, years),
        legend = {
            LegendDot(Nivy, stringResource(R.string.simulator_with_it))
            if (planned) {
                Spacer(Modifier.width(12.dp))
                LegendDot(Gray, stringResource(R.string.simulator_without))
            }
        },
    ) {
        SavingsChart(projection, planned, guide)
        AxisLabels(monthAxis(months.map { it.month }))
        Spacer(Modifier.height(16.dp))
        val lowest = savings.lowest
        PanelNote(
            stringResource(R.string.simulator_lowest, approxAmount(lowest.likely), currency, monthYear(lowest.month))
        )
        Spacer(Modifier.height(6.dp))
        SavingsNote(busierNote(projection, now, currency))
        if (planned) {
            val with = savings.with.last().likely
            val without = savings.without.last()
            Spacer(Modifier.height(6.dp))
            SavingsNote(
                stringResource(
                    if (without >= with) R.string.simulator_without_it_by else R.string.simulator_without_it_by_less,
                    approxAmount(without),
                    currency,
                    monthYear(months.last().month),
                    approxAmount(abs(without - with)),
                )
            )
        }
        savings.backBy?.let { back ->
            Spacer(Modifier.height(6.dp))
            SavingsNote(stringResource(R.string.simulator_back_by, approxAmount(start), currency, monthYear(back)))
        }
    }
}

@Composable
private fun SavingsNote(text: String) {
    Text(
        modifier = Modifier.padding(horizontal = 8.dp),
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(color = Gray),
    )
}

// How low a busier month takes the savings, and how many months of spending that is.
@Composable
@ReadOnlyComposable
private fun busierNote(projection: Projection, now: Double, currency: String): String {
    val low = projection.savings.lowest.low
    val most = projection.most.month
    val spending = most.usual.spending + most.spent
    if (low <= 0 || spending <= 0) {
        return stringResource(
            R.string.simulator_as_low_as_short,
            approxAmount(low),
            currency,
            formatAmount(now, currency),
        )
    }
    val months = (low / spending).roundToInt()
    val spendingMonths = if (months < 1) {
        stringResource(R.string.simulator_less_than_a_month)
    } else {
        pluralStringResource(R.plurals.simulator_months_of_spending, months, months)
    }
    return stringResource(
        R.string.simulator_as_low_as,
        approxAmount(low),
        currency,
        spendingMonths,
        formatAmount(now, currency),
    )
}

@Composable
private fun SavingsChart(projection: Projection, planned: Boolean, guide: Pair<Int, String>?) {
    val savings = projection.savings
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val measurer = rememberTextMeasurer()
    val pointStyle = MaterialTheme.typography.labelSmall.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.ExtraBold,
    )
    val guideStyle = MaterialTheme.typography.labelSmall.copy(color = Gray)
    val lowestIndex = projection.months.indexOfFirst { it.month == savings.lowest.month }.coerceAtLeast(0)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
    ) {
        val count = savings.with.size
        val values = savings.with.flatMap { listOf(it.low, it.high) } + if (planned) savings.without else emptyList()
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
            drawLine(
                Gray,
                Offset(x(index), 0f),
                Offset(x(index), size.height),
                1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
            )
            val text = measurer.measure(label, guideStyle)
            val left = x(index) + 6.dp.toPx()
            // Beside the line, or before it when it doesn't fit after.
            val fits = left + text.size.width <= size.width
            drawText(text, topLeft = Offset(if (fits) left else x(index) - 6.dp.toPx() - text.size.width, 0f))
        }
        val band = Path().apply {
            moveTo(x(0), y(savings.with[0].high))
            for (index in 1 until count) lineTo(x(index), y(savings.with[index].high))
            for (index in count - 1 downTo 0) lineTo(x(index), y(savings.with[index].low))
            close()
        }
        drawPath(band, Nivy.copy(alpha = LikelyBandAlpha))
        if (planned) {
            val without = Path().apply {
                moveTo(x(0), y(savings.without[0]))
                for (index in 1 until count) lineTo(x(index), y(savings.without[index]))
            }
            drawPath(
                without,
                Gray,
                style = Stroke(
                    2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())),
                ),
            )
        }
        chartLine(savings.with.indices.map { Offset(x(it), y(savings.with[it].likely)) }, Nivy)
        val point = Offset(x(lowestIndex), y(savings.with[lowestIndex].likely))
        pointInRing(point, Nivy, panel)
        val text = measurer.measure(approxAmount(savings.lowest.likely), pointStyle)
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
private val LowestLabelRoom = 20.dp
