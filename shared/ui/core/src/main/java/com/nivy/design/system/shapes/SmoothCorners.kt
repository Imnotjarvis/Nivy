package com.nivy.design.system.shapes

import android.os.Build
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** A block's corners, all of [radius], on the app's curve ([smoothCorner]). */
fun smoothCorners(radius: Dp): CornerBasedShape = smoothCorners(radius, radius, radius, radius)

/** A block's corners, each of its own radius, square unless given one, on the app's curve ([smoothCorner]). */
fun smoothCorners(
    topStart: Dp = 0.dp,
    topEnd: Dp = 0.dp,
    bottomEnd: Dp = 0.dp,
    bottomStart: Dp = 0.dp,
): CornerBasedShape = if (DrawsSmoothCorners) {
    SmoothCornerShape(CornerSize(topStart), CornerSize(topEnd), CornerSize(bottomEnd), CornerSize(bottomStart))
} else {
    RoundedCornerShape(topStart, topEnd, bottomEnd, bottomStart)
}

/**
 * How far along a block's sides its corners of [radius] reach, with room for their whole curve: past
 * there, its sides are straight.
 */
fun cornerReach(radius: Dp = AppCornerRadius.value): Dp =
    if (DrawsSmoothCorners) radius * Smooth.first().x else radius

// Android 9 draws no shadow under an outline that isn't convex, which rounding can make of the smooth
// one, by less than a pixel: there, corners stay quarter circles.
private val DrawsSmoothCorners = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

/**
 * Corners on the app's curve ([smoothCorner]). Where no corner has room for more than a quarter circle,
 * as on a pill, the outline is a rounded rectangle, the quickest to draw and to clip to.
 */
internal class SmoothCornerShape(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
) : CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart) {
    override fun copy(topStart: CornerSize, topEnd: CornerSize, bottomEnd: CornerSize, bottomStart: CornerSize) =
        SmoothCornerShape(topStart, topEnd, bottomEnd, bottomStart)

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        val ltr = layoutDirection == LayoutDirection.Ltr
        val topLeft = if (ltr) topStart else topEnd
        val topRight = if (ltr) topEnd else topStart
        val bottomRight = if (ltr) bottomEnd else bottomStart
        val bottomLeft = if (ltr) bottomStart else bottomEnd

        // The room a corner has: its part of its two sides, shared with the corners at their other ends.
        fun room(radius: Float, across: Float, down: Float) =
            minOf(size.width * share(radius, across), size.height * share(radius, down))

        // Clockwise from the left side, each coming in along one side and going out along the next.
        val corners = listOf(
            Corner(topLeft, room(topLeft, topRight, bottomLeft)) { Offset(it.y, it.x) },
            Corner(topRight, room(topRight, topLeft, bottomRight)) { Offset(size.width - it.x, it.y) },
            Corner(bottomRight, room(bottomRight, bottomLeft, topRight)) {
                Offset(size.width - it.y, size.height - it.x)
            },
            Corner(bottomLeft, room(bottomLeft, bottomRight, topLeft)) { Offset(it.x, size.height - it.y) },
        )
        return if (corners.all { it.room - it.radius < HalfPixel }) {
            Outline.Rounded(
                RoundRect(
                    rect = size.toRect(),
                    topLeft = CornerRadius(topLeft),
                    topRight = CornerRadius(topRight),
                    bottomRight = CornerRadius(bottomRight),
                    bottomLeft = CornerRadius(bottomLeft),
                )
            )
        } else {
            Outline.Generic(path(corners))
        }
    }

    // By value, so a shape made again, as every read of the app's shapes makes one, isn't drawn again.
    override fun equals(other: Any?) = other is SmoothCornerShape && topStart == other.topStart &&
        topEnd == other.topEnd && bottomEnd == other.bottomEnd && bottomStart == other.bottomStart

    override fun hashCode() = listOf(topStart, topEnd, bottomEnd, bottomStart).hashCode()
}

// A corner of [radius] with [room] along its sides; [place] puts its curve's points in the block.
private class Corner(val radius: Float, val room: Float, val place: (Offset) -> Offset)

// How much of a side is the corner's of [radius], with one of [other] at its other end.
private fun share(radius: Float, other: Float) = if (radius == 0f) 0f else radius / (radius + other)

// Along the [corners]' curves, each three of them, and straight from one corner to the next.
private fun path(corners: List<Corner>) = Path().apply {
    corners.forEachIndexed { index, corner ->
        val points = smoothCorner(corner.radius, corner.room).map(corner.place)
        val start = points.first()
        if (index == 0) moveTo(start.x, start.y) else lineTo(start.x, start.y)
        points.drop(1).chunked(PointsACurve).forEach { (from, to, end) ->
            cubicTo(from.x, from.y, to.x, to.y, end.x, end.y)
        }
    }
    close()
}

/**
 * The app's corner curve, an iPhone's: a side starts to bend 1.53 times the [radius] before the
 * corner, not 1 as on a quarter circle, eases into the bend and comes out of it the same way. It
 * leaves a quarter circle by 1.4% of the radius at most. With less [room] than that along its sides,
 * it's as near to the iPhone's as fits: a quarter circle where there's only the radius, as on a pill.
 * So a square block goes from square, through a rounded square, to a circle as its corners grow.
 *
 * Its points, each as its distances from the corner's tip along the side it comes in by (x) and the one
 * it goes out by (y): where the first curve starts, then each curve's two handles and its end. A
 * square corner is its tip alone.
 */
internal fun smoothCorner(radius: Float, room: Float): List<Offset> {
    if (radius == 0f) return listOf(Offset.Zero)
    val reach = Smooth.first().x
    val smoothness = ((room / radius - 1f) / (reach - 1f)).coerceIn(0f, 1f)
    val half = QuarterCircle.zip(Smooth) { circle, smooth -> (circle + (smooth - circle) * smoothness) * radius }
    // The other half is its mirror image across the corner's diagonal.
    return half + half.reversed().map { Offset(it.y, it.x) }
}

private const val PointsACurve = 3

// Less room than this past the radius makes no difference that shows.
private const val HalfPixel = 0.5f

// Half of the curve UIKit draws for a corner of radius 1, as measured from its paths: Apple doesn't
// publish it. Its first curve, from the side to the bend, then the first handle of the bend's.
private val Smooth = listOf(
    Offset(1.5286649847f, 0f),
    Offset(1.0884929576f, 0f),
    Offset(0.8684069441f, 0f),
    Offset(0.6314937928f, 0.0749113878f),
    Offset(0.3728238266f, 0.1690595560f),
)

// Half of a quarter circle of radius 1 in the same curves, parted at the same angle, so that the points
// of one go straight to those of the other.
private val QuarterCircle = run {
    val bend = Smooth[PointsACurve]
    val angle = atan2(1f - bend.x, 1f - bend.y)
    val along = Offset(cos(angle), -sin(angle))
    val end = Offset(1f - sin(angle), 1f - cos(angle))
    val sideHandle = arcHandle(angle)
    val bendHandle = arcHandle(PI.toFloat() / 2 - 2 * angle)
    listOf(Offset(1f, 0f), Offset(1f - sideHandle, 0f), end + along * sideHandle, end, end - along * bendHandle)
}

// How far a curve's handles are from its ends to draw [angle] of a circle of radius 1.
@Suppress("MagicNumber")
private fun arcHandle(angle: Float) = 4f / 3f * tan(angle / 4)
