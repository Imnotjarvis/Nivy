package com.nivy.wallet.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.motion.appearTween
import kotlinx.collections.immutable.ImmutableList
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** A slice of a [PieChart]: its [color], and the [amount] it stands for. */
@Immutable
internal data class PieSlice(val color: Color, val amount: Double)

/**
 * A donut of [slices], clockwise from the top, around a hole that shows the panel it's on. With one
 * [picked], by its index, the others fade, in 200 ms; a tap on a slice reports its index, and a tap
 * elsewhere null.
 */
@Composable
internal fun PieChart(slices: ImmutableList<PieSlice>, picked: Int?, onTap: (Int?) -> Unit) {
    val arcs = remember(slices) { arcs(slices) }
    // Read as they're drawn.
    val shown = slices.indices.map { index ->
        key(index) {
            val whole = picked == null || index == picked
            animateFloatAsState(if (whole) 1f else FadedAlpha, appearTween(), label = "slice")
        }
    }
    val currentOnTap by rememberUpdatedState(onTap)
    val gapColor = MaterialTheme.colorScheme.surfaceVariant
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentWidth()
            .size(Radius * 2)
            .testTag("pie_chart")
            .pointerInput(arcs) {
                detectTapGestures { tap ->
                    val fromCenter = tap - size.center.toOffset()
                    val onRing = fromCenter.getDistance() in HoleRadius.toPx()..Radius.toPx()
                    currentOnTap(if (onRing) arcs.under(fromCenter) else null)
                }
            },
    ) {
        // Each slice is a stroke as wide as the ring, along the circle halfway between its edges.
        val ring = Radius.toPx() - HoleRadius.toPx()
        arcs.forEachIndexed { index, arc ->
            drawArc(
                color = arc.color,
                alpha = shown[index].value,
                startAngle = (arc.start - QuarterTurn).toFloat(),
                sweepAngle = arc.sweep.toFloat(),
                useCenter = false,
                topLeft = Offset(ring / 2, ring / 2),
                size = Size(size.width - ring, size.height - ring),
                style = Stroke(ring),
            )
        }
        // The panel's color between two slices that are greys, or of the same color, sets them apart.
        arcs.forEachIndexed { index, arc ->
            val before = arcs[(index + arcs.size - 1) % arcs.size]
            if (arc === before || !(ColorMode.minimal || arc.color == before.color)) return@forEachIndexed
            val angle = Math.toRadians(arc.start - QuarterTurn)
            val outward = Offset(cos(angle).toFloat(), sin(angle).toFloat())
            drawLine(
                color = gapColor,
                start = center + outward * HoleRadius.toPx(),
                end = center + outward * Radius.toPx(),
                strokeWidth = GapWidth.toPx(),
            )
        }
    }
}

// A slice's place on the ring, in degrees clockwise from the top.
private class Arc(val color: Color, val start: Double, val sweep: Double)

private fun arcs(slices: List<PieSlice>): List<Arc> {
    val total = slices.sumOf { it.amount }
    var start = 0.0
    return slices.map { slice ->
        Arc(slice.color, start, sweep = FullTurn * slice.amount / total).also { start += it.sweep }
    }
}

// Which slice a point is on, by its angle from the ring's center: 0 at 3 o'clock, as atan2 counts it.
private fun List<Arc>.under(point: Offset): Int {
    val angle = (Math.toDegrees(atan2(point.y, point.x).toDouble()) + QuarterTurn).mod(FullTurn)
    return indexOfLast { it.start <= angle }
}

// Angles in degrees; slices start at the top, a quarter turn before 0 (3 o'clock).
private const val FullTurn = 360.0
private const val QuarterTurn = 90.0

// The donut's outer edge, and the hole's: inside it the panel shows.
private val Radius = 112.dp
private val HoleRadius = 50.dp

private val GapWidth = 2.dp

// How much of its color a slice keeps while another one is picked.
private const val FadedAlpha = 0.15f
