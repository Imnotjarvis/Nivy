package com.nivy.wallet.ui.component

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.wallet.domain.pure.forecast.Band

// What the charts of the stats screens, and of an account's value, draw alike.

/** The width of a chart's main line. */
val ChartLineWidth = 3.dp

/** A marked point on a chart's line. */
val ChartPoint = 4.5.dp

/** The ring around a marked point, which a chart also leaves room for at its edges. */
val ChartPointRing = 7.dp

/** The alpha of the band an outlook's likely values stay within. */
const val LikelyBandAlpha = 0.2f

/** The alpha of an area between two lines that stands for an amount, and of its key ([LegendMark.Area]). */
const val ShadeAlpha = 0.2f

/** A line through [points] in [color], over a light, even fill in that color down to [bottom]. */
fun DrawScope.lineOverArea(points: List<Offset>, color: Color, bottom: Float = size.height) {
    if (points.isEmpty()) return
    val foot = listOf(Offset(points.first().x, bottom), Offset(points.last().x, bottom))
    drawPath(areaBetween(points, foot), color.copy(alpha = AreaAlpha))
    chartLine(points, color)
}

/** A line through [points] in [color], [width] wide, with round ends and corners. */
fun DrawScope.chartLine(points: List<Offset>, color: Color, width: Dp = ChartLineWidth) {
    drawPath(linePath(points), color, style = Stroke(width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** The stroke of what's likely ahead, dotted: apart from what's planned, dashed, in minimal colors too. */
internal fun DrawScope.likelyStroke(): Stroke = Stroke(
    LikelyWidth.toPx(),
    cap = StrokeCap.Round,
    join = StrokeJoin.Round,
    pathEffect = PathEffect.dashPathEffect(floatArrayOf(DotLength, LikelyGap.toPx())),
)

/** The stroke of what's planned or known ahead, dashed: apart from what's likely, dotted. */
internal fun DrawScope.plannedStroke(): Stroke = Stroke(
    PlannedWidth.toPx(),
    cap = StrokeCap.Round,
    join = StrokeJoin.Round,
    pathEffect = PathEffect.dashPathEffect(floatArrayOf(PlannedDash.toPx(), PlannedDash.toPx())),
)

/** A line through [points] in [color], dotted, as what's likely ahead is drawn. */
fun DrawScope.likelyLine(points: List<Offset>, color: Color) {
    drawPath(linePath(points), color, style = likelyStroke())
}

/**
 * What's likely ahead, a band for each of [bands], which [at] gives the place of an amount on: the range
 * that 8 runs in 10 stay within and, dotted through it, the likely line, whose points it gives.
 */
fun DrawScope.likelyAhead(bands: List<Band>, color: Color, at: (index: Int, amount: Double) -> Offset): List<Offset> {
    fun line(amount: (Band) -> Double) = bands.mapIndexed { index, band -> at(index, amount(band)) }
    drawPath(areaBetween(line(Band::high), line(Band::low)), color.copy(alpha = LikelyBandAlpha))
    return line(Band::likely).also { likelyLine(it, color) }
}

/** A line through [points] in [color], dashed, as what's planned or known ahead is drawn. */
fun DrawScope.plannedLine(points: List<Offset>, color: Color) {
    if (points.size > 1) drawPath(linePath(points), color, style = plannedStroke())
}

/** A thin line in [color], dashed: an average, a limit, today. The dashes are [dash] long, and as far apart. */
fun DrawScope.dashedLine(color: Color, from: Offset, to: Offset, width: Dp = 1.dp, dash: Dp = 4.dp) {
    drawLine(
        color,
        from,
        to,
        width.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash.toPx(), dash.toPx())),
    )
}

/**
 * [outline] lightly filled in [color], inside an edge in the full color: an amount that isn't final
 * yet, as a part not over yet, a planned split or the usual pace. The edge keeps the mark at full
 * strength, where a faded one could be lost on the panel; the light fill tells it from a filled
 * one, which is final.
 */
fun DrawScope.lightFilled(outline: Path, color: Color) {
    drawPath(outline, color.copy(alpha = color.alpha * LightFillAlpha))
    outlined(outline, color)
}

/**
 * [outline]'s edge alone, inside it, in [color]: a bar, or a part of one, of a time the chart only
 * partly covers.
 */
fun DrawScope.outlined(outline: Path, color: Color) {
    // Twice as wide as the edge, half of it clipped off: the edge stays inside the outline.
    clipPath(outline) { drawPath(outline, color, style = Stroke(MarkEdge.toPx() * 2)) }
}

/** A rounded bar from [topLeft], [size] big, as a [Path] for [lightFilled] and [outlined]. */
fun roundBar(topLeft: Offset, size: Size, radius: Float): Path = Path().apply {
    addRoundRect(RoundRect(Rect(topLeft, size), CornerRadius(minOf(radius, size.width / 2, size.height / 2))))
}

/** A point on a line, in a [ring] of the panel's color that parts it from the line. */
fun DrawScope.pointInRing(
    center: Offset,
    color: Color,
    ring: Color,
    radius: Dp = ChartPoint,
    ringRadius: Dp = ChartPointRing,
) {
    drawCircle(ring, ringRadius.toPx(), center)
    drawCircle(color, radius.toPx(), center)
}

/** Straight from each of these [points] to the next. */
fun linePath(points: List<Offset>): Path = Path().apply {
    points.forEachIndexed { index, point -> if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y) }
}

/** What's between a [line] and [another], from their first points to their last. */
fun areaBetween(line: List<Offset>, another: List<Offset>): Path =
    linePath(line + another.asReversed()).apply { close() }

private const val AreaAlpha = 0.12f
private val PlannedWidth = 2.5.dp
private val PlannedDash = 4.dp
private const val DotLength = 0.01f
private val LikelyWidth = 3.dp
private val LikelyGap = 6.dp

// How strong a light fill is, and how wide the edge around it, or an outline, is.
private const val LightFillAlpha = 0.35f
private val MarkEdge = 1.5.dp
