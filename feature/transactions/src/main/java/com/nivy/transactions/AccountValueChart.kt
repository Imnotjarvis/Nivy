package com.nivy.transactions

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.ui.R
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendMark
import com.nivy.wallet.ui.component.lineOverArea
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy

/** The key of [ValueLines]: the value a line, the money invested dashed, as they're drawn. */
@Composable
internal fun ValueLegend() {
    LegendDot(color = Nivy, label = stringResource(R.string.value), mark = LegendMark.Line)
    if (hidesInvested()) return
    Spacer(Modifier.width(12.dp))
    LegendDot(color = Gray, label = stringResource(R.string.invested), mark = LegendMark.Dashed)
}

/**
 * Whether the money invested is left out from under a value's line, and from the key: while only some amounts are
 * hidden, as on one scale with the value it would tell what that was.
 */
internal fun hidesInvested(): Boolean = AmountPrivacy.hidesHint(AmountKind.Mixed)

/**
 * An account's [values] at each month's end, as an answer draws them, the last one's marked, over the money
 * [invested] then, a dashed step, unless that would tell them ([hidesInvested]). Both are over lines at round
 * amounts, named on the right, next to the latest value ([AmountAxis]). The [months] go under them.
 */
@Composable
internal fun ValueLines(
    values: List<Double>,
    invested: List<Double>,
    months: @Composable ColumnScope.() -> Unit,
) {
    val under = if (hidesInvested()) emptyList() else invested
    val axis = amountAxis(values + under)
    val line = MaterialTheme.colorScheme.surface
    Column(axis.besideNames) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(axis.height)
        ) {
            val slot = size.width / values.size
            fun x(index: Int) = index * slot + slot / 2
            fun y(amount: Double) = axis.heightOf(amount, this)
            axis.draw(this, line)

            val steps = under.flatMapIndexed { index, amount ->
                listOf(Offset(x(index), y(under[maxOf(index - 1, 0)])), Offset(x(index), y(amount)))
            }.drop(1)
            // On to the lines' end, so that the last month's is a step too.
            investedLine(steps + under.takeLast(1).map { Offset(size.width, y(it)) }, Gray)

            val points = values.mapIndexed { index, value -> Offset(x(index), y(value)) }
            lineOverArea(points, Nivy, bottom = axis.foot(this))
            points.forEachIndexed { index, point ->
                val radius = if (index == points.lastIndex) PointRadius * 2 else PointRadius
                drawCircle(Nivy, radius = radius.toPx(), center = point)
            }
        }
        months()
    }
}

/** The money invested in an account, a dashed step in [color] through its [corners]. */
internal fun DrawScope.investedLine(corners: List<Offset>, color: Color) {
    val line = Path().apply {
        corners.forEachIndexed { index, corner ->
            if (index == 0) moveTo(corner.x, corner.y) else lineTo(corner.x, corner.y)
        }
    }
    drawPath(
        line,
        color = color,
        style = Stroke(
            width = DashWidth.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(Dash.toPx(), Dash.toPx())),
            join = StrokeJoin.Round,
        ),
    )
}

private val PointRadius = 3.dp
private val DashWidth = 2.dp
private val Dash = 5.dp
