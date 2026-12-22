package com.nivy.wallet.ui.component

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.nivy.design.system.haptics.pointPassed
import kotlin.math.roundToInt

// Drag to read: a finger on a line chart holds a point, which the chart marks and its panel reads.

/**
 * The point a finger at [x] holds, on a chart [width] wide whose [points] are spread evenly from
 * its left edge to its right: the nearest, kept within [allowed].
 */
fun heldPoint(x: Float, width: Float, points: Int, allowed: IntRange): Int {
    if (width <= 0f || points < 2) return allowed.first
    return (x / width * (points - 1)).roundToInt().coerceIn(allowed)
}

/**
 * Holds one of [points] while a finger is down, from the press and as it moves sideways, telling
 * [onHold] which, and null once let go. Sideways moves are taken, so nothing behind the chart reads
 * them as a swipe; one up or down goes to the page, to scroll it, and lets go. The phone ticks
 * through [haptics] at each point it moves to, not at the press; where points are too close to tell
 * apart, only when the [mark] they're at is another.
 */
fun Modifier.holdPoints(
    points: Int,
    allowed: IntRange,
    haptics: HapticFeedback,
    mark: (Int) -> Int = { it },
    onHold: (Int?) -> Unit,
): Modifier =
    pointerInput(points, allowed, haptics) {
        fun pointAt(x: Float) = heldPoint(x, size.width.toFloat(), points, allowed)
        awaitEachGesture {
            val down = awaitFirstDown()
            var held = pointAt(down.position.x)
            onHold(held)
            fun move(change: PointerInputChange) {
                change.consume()
                val point = pointAt(change.position.x)
                if (mark(point) != mark(held)) haptics.pointPassed()
                held = point
                onHold(point)
            }
            // Null once lifted, or once the page has taken the move as a scroll.
            val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> move(change) }
            if (drag != null) horizontalDrag(drag.id, ::move)
            onHold(null)
        }
    }

/**
 * A held point at [point]: a hairline down the chart in [line], the axis labels' grey, and the
 * point in [color], parted from it by a ring of the panel's [ring] color.
 */
fun DrawScope.heldMarker(point: Offset, color: Color, ring: Color, line: Color) {
    drawLine(line, Offset(point.x, 0f), Offset(point.x, size.height), strokeWidth = HeldLineWidth.toPx())
    pointInRing(point, color, ring, ChartPoint, ChartPoint + HeldRing)
}

private val HeldLineWidth = 1.dp
private val HeldRing = 2.dp
