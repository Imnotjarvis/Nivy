package com.nivy.wallet.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed

// Bars set against what each had, as Budgets draws a range's months and Insights a budget's, and what
// Budgets' other range charts share with them.

/** How high a chart's bars may go, over the highest of the [amounts]: 1 when there's nothing to draw. */
fun barsTop(amounts: List<Double>): Double =
    amounts.maxOrNull()?.takeIf { it > 0 }?.times(BarsHeadroom) ?: 1.0

/** Each of [count] bars, centered on its slot: half of it, and no wider than a bar reads well. */
fun DrawScope.eachBar(count: Int, draw: (index: Int, left: Float, width: Float) -> Unit) {
    val slot = size.width / count
    val bar = minOf(slot * TrackBarFraction, MaxBar.toPx())
    repeat(count) { draw(it, it * slot + (slot - bar) / 2, bar) }
}

/**
 * A bar for each time of what it spent, its [fills], as its [looks] has it, red past what it had, its
 * [tracks]: a grey tick where that ends, or, once past it, a gap in the bar. Without [tracks] the bars stand
 * alone, none of them red.
 */
@Composable
fun TrackBars(
    tracks: List<Double>?,
    fills: List<Double>,
    looks: List<BarLook>,
    color: Color,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val red = expenseRed(panel)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(height)
    ) {
        val top = barsTop(tracks.orEmpty() + fills)
        fun h(amount: Double) = (amount.coerceAtLeast(0.0) / top).toFloat() * size.height
        eachBar(fills.size) { index, left, bar ->
            val radius = minOf(bar / 2, TrackBarRadius.toPx())
            val track = tracks?.get(index)
            val over = track != null && fills[index] > track
            val had = h(track ?: 0.0)
            val spent = h(fills[index])
            val fill = if (over) red else color
            lookBar(looks[index], fill, Offset(left, size.height - spent), Size(bar, spent), radius)
            if (had > 0) {
                val y = size.height - had
                if (over) {
                    // Where the time's money ended.
                    drawLine(panel, Offset(left, y), Offset(left + bar, y), strokeWidth = OverMark.toPx())
                } else {
                    // What the time had: a grey tick, a little wider than the bar.
                    val past = TickPast.toPx()
                    drawLine(
                        Gray,
                        Offset(left - past, y),
                        Offset(left + bar + past, y),
                        strokeWidth = TickWidth.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}

private const val TrackBarFraction = 0.5f

/** How far over the highest bar a chart's top is, as a share of it. */
const val BarsHeadroom = 1.08

private val MaxBar = 28.dp
private val TrackBarRadius = 6.dp
private val OverMark = 2.dp
private val TickWidth = 2.dp
private val TickPast = 2.dp
