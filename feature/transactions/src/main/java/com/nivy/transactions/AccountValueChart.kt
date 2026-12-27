package com.nivy.transactions

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.ui.R
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendMark
import com.nivy.wallet.ui.component.lineOverArea
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import kotlinx.collections.immutable.ImmutableList

/**
 * An investment account's value at each month's end, as the net worth line on Trends, over the money
 * invested, a dashed step: the gap between them is the gain. While only some amounts are hidden, the value is
 * alone: what was invested, on one scale with it, would tell what it was worth.
 */
@Composable
internal fun ValueChart(
    points: ImmutableList<ValuePoint>,
    modifier: Modifier = Modifier,
) {
    ChartPanel(
        modifier = modifier.testTag("account_value_chart"),
        title = stringResource(R.string.value),
        legend = { ValueLegend() },
    ) {
        ValueLines(values = points.map { it.value }, invested = points.map { it.invested })
        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEachIndexed { index, point ->
                Text(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 8.dp),
                    text = point.month.displayName().take(MonthLabelLength),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    style = MaterialTheme.typography.labelSmall.copy(
                        // The current month, as the last one on Trends.
                        color = if (index == points.lastIndex) MaterialTheme.colorScheme.onSurface else Gray,
                    ),
                )
            }
        }
    }
}

/** The key of an account's value chart: the value a line, the money invested dashed, as [ValueLines] draws them. */
@Composable
internal fun ValueLegend() {
    LegendDot(color = Nivy, label = stringResource(R.string.value), mark = LegendMark.Line)
    if (hidesInvested()) return
    Spacer(Modifier.width(12.dp))
    LegendDot(color = Gray, label = stringResource(R.string.invested), mark = LegendMark.Dashed)
}

// Whether the money invested is left out from under the value's line, and from the key.
private fun hidesInvested(): Boolean = AmountPrivacy.hidesHint(AmountKind.Mixed)

/**
 * An account's [values] at each month's end, the last one's marked, over the money [invested] then, a dashed
 * step, unless that would tell them ([ValueChart]).
 */
@Composable
internal fun ValueLines(values: List<Double>, invested: List<Double>) {
    val under = if (hidesInvested()) emptyList() else invested
    val all = values + under
    val min = all.min()
    val span = (all.max() - min).takeIf { it > 0 } ?: 1.0
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
    ) {
        val slot = size.width / values.size
        val padding = PointRadius.toPx() * 3
        val chartHeight = size.height - 2 * padding
        fun x(index: Int) = index * slot + slot / 2
        fun y(amount: Double) = padding + ((min + span - amount) / span).toFloat() * chartHeight

        val steps = Path().apply {
            under.forEachIndexed { index, amount ->
                if (index == 0) {
                    moveTo(x(index), y(amount))
                } else {
                    lineTo(x(index), y(under[index - 1]))
                    lineTo(x(index), y(amount))
                }
            }
        }
        drawPath(
            steps,
            color = Gray,
            style = Stroke(
                width = DashWidth.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(Dash.toPx(), Dash.toPx())),
                join = StrokeJoin.Round,
            ),
        )

        val points = values.mapIndexed { index, value -> Offset(x(index), y(value)) }
        lineOverArea(points, Nivy)
        points.forEachIndexed { index, point ->
            val radius = if (index == points.lastIndex) PointRadius * 2 else PointRadius
            drawCircle(Nivy, radius = radius.toPx(), center = point)
        }
    }
}

private const val MonthLabelLength = 3
private val PointRadius = 3.dp
private val DashWidth = 2.dp
private val Dash = 5.dp
