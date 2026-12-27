package com.nivy.reports.trends

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.haptics.pointPassed
import com.nivy.wallet.domain.pure.forecast.AmountLine
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.domain.pure.forecast.Curve
import com.nivy.wallet.domain.pure.forecast.SpreadPoints
import com.nivy.wallet.ui.component.ChartLabel
import com.nivy.wallet.ui.component.LabelRoom
import com.nivy.wallet.ui.component.approxAmount
import com.nivy.wallet.ui.component.drawLabel
import com.nivy.wallet.ui.component.placeLabels
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy

/**
 * The months ahead as ridges, one behind the other, a curve each along the line they share: across,
 * the net worth a run ends the month at; up, how many runs end there. What's under the [target] is
 * red, its amount, [targetLabel], over the line it draws across the months' floors, or its room alone
 * while amounts are hidden. [names] are the months'. With an [onPick], a tap picks the month
 * [RidgeLayout.pick] finds.
 */
@Composable
internal fun RidgesChart(
    curves: List<Curve>,
    names: List<String>,
    target: Double,
    targetLabel: String,
    modifier: Modifier = Modifier,
    onPick: ((Int) -> Unit)? = null,
) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val forecast = Nivy
    val under = expenseRed(panel)
    val text = MaterialTheme.colorScheme.onSurface
    val measurer = rememberTextMeasurer()
    val nameStyle = MaterialTheme.typography.labelSmall.copy(color = Gray, fontWeight = FontWeight.Bold)
    val targetStyle = MaterialTheme.typography.labelSmall.copy(color = text, fontWeight = FontWeight.ExtraBold)
    val nameTexts = names.map { measurer.measure(it, nameStyle) }
    val targetText = measurer.measure(targetLabel, targetStyle)
    val pick = rememberUpdatedState(onPick)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(AheadChartHeight)
            .picks(curves, pick)
    ) {
        val layout = ridgeLayout(size.width, size.height, curves)
        val back = curves.lastIndex
        // The target across the months' floors, then up from the furthest one's: what the ridges
        // before it leave showing.
        drawLine(
            text,
            Offset(layout.x(target, 0), layout.base(0)),
            Offset(layout.x(target, back), layout.base(back)),
            TargetWidth.toPx(),
        )
        for (month in curves.indices.reversed()) {
            val shade = RidgeShades[month.coerceAtMost(RidgeShades.lastIndex)]
            ridge(layout, month, target, lerp(under, panel, shade), lerp(forecast, panel, shade), panel)
            if (month == back) targetWall(layout, target, targetText, text)
            val name = nameTexts[month]
            drawText(name, topLeft = Offset(month * layout.stepX, layout.base(month) - name.size.height))
        }
    }
}

// The month under a tap on the ridges of [curves] goes to the latest [onPick]; no gesture without one.
private fun Modifier.picks(curves: List<Curve>, onPick: State<((Int) -> Unit)?>): Modifier =
    if (onPick.value == null) {
        this
    } else {
        pointerInput(curves) {
            detectTapGestures {
                val layout = ridgeLayout(size.width.toFloat(), size.height.toFloat(), curves)
                onPick.value?.invoke(layout.pick(it.x, it.y))
            }
        }
    }

// The ridges' layout on a canvas of [width] by [height] px.
private fun Density.ridgeLayout(width: Float, height: Float, curves: List<Curve>) = RidgeLayout(
    width = width,
    height = height,
    nameRoom = NameRoom.toPx(),
    stepX = RidgeStepX.toPx(),
    stepY = RidgeStepY.toPx(),
    tall = height - OverRidges.toPx(),
    floorInset = FloorInset.toPx(),
    line = curves.first().line,
    curves = curves.map { it.heights },
)

// The [month]'s ridge: [under] left of the [target], [over] right of it, the [panel]'s color along
// its top and its floor, so the ridge before it stands apart.
private fun DrawScope.ridge(layout: RidgeLayout, month: Int, target: Double, under: Color, over: Color, panel: Color) {
    val base = layout.base(month)
    val top = (0 until SpreadPoints).map { Offset(layout.pointX(month, it), layout.pointY(month, it)) }
    val body = Path().apply {
        moveTo(top.first().x, base)
        top.forEach { lineTo(it.x, it.y) }
        lineTo(top.last().x, base)
        close()
    }
    val cut = layout.x(target, month)
    clipRect(right = cut) { drawPath(body, under) }
    clipRect(left = cut) { drawPath(body, over) }
    drawPath(
        Path().apply { top.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } },
        panel,
        style = Stroke(EdgeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawLine(panel, Offset(top.first().x, base), Offset(top.last().x, base), EdgeWidth.toPx())
}

// The target up from the furthest month's floor, over its ridge, its amount over it, inside the canvas.
// While amounts are hidden, the line is as tall without it.
private fun DrawScope.targetWall(layout: RidgeLayout, target: Double, label: TextLayoutResult, color: Color) {
    val back = layout.curves.lastIndex
    val base = layout.base(back)
    val cut = layout.x(target, back)
    val wall = (base - layout.tall - WallGap.toPx()).coerceAtLeast(label.size.height + LabelGap.toPx())
    drawLine(color, Offset(cut, base), Offset(cut, wall), TargetWidth.toPx())
    if (AmountPrivacy.hides(AmountKind.Mixed)) return
    val left = (cut - label.size.width / 2f).coerceIn(0f, (size.width - label.size.width).coerceAtLeast(0f))
    drawText(label, topLeft = Offset(left, wall - label.size.height - LabelGap.toPx()))
}

/**
 * The [month] picked, face on across the panel: where its runs end along its own line, cut in the
 * panel's color at the [band]'s low, middle and high, their amounts over it, and the [target] across,
 * its amount, [targetLabel], on top; while amounts are hidden, none of them, their room kept. A tap
 * goes back, to [onBack]; a drag sideways moves the target, snapped by [snap], to [onTarget], with a
 * tick as it passes the low, middle or high, and doesn't move the page behind.
 */
@Composable
internal fun FaceChart(
    month: MonthSpread,
    band: Band,
    target: Double,
    targetLabel: String,
    snap: (Double) -> Double,
    onBack: () -> Unit,
    onTarget: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val forecast = Nivy
    val under = expenseRed(panel)
    val text = MaterialTheme.colorScheme.onSurface
    val measurer = rememberTextMeasurer()
    val markStyle = MaterialTheme.typography.labelSmall.copy(color = text, fontWeight = FontWeight.ExtraBold)
    val targetStyle = MaterialTheme.typography.labelSmall.copy(color = Gray, fontWeight = FontWeight.Bold)
    val marks = listOf(band.low, band.likely, band.high).map { it to measurer.measure(approxAmount(it), markStyle) }
    val targetText = measurer.measure(targetLabel, targetStyle)
    val curve = month.alone
    val back by rememberUpdatedState(onBack)
    val haptics = LocalHapticFeedback.current
    // Tells how many of the marks the target is then at or past.
    val move: (Float, Int) -> Int = { x, width ->
        val amount = snap(curve.line.amountAt(x, width))
        onTarget(amount)
        marks.count { (mark, _) -> mark <= amount }
    }
    val drag by rememberUpdatedState(move)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(AheadChartHeight)
            .pointerInput(Unit) { detectTapGestures { back() } }
            .pointerInput(haptics) {
                var past = 0
                detectHorizontalDragGestures(onDragStart = { past = drag(it.x, size.width) }) { change, _ ->
                    change.consume()
                    val moved = drag(change.position.x, size.width)
                    if (moved != past) haptics.pointPassed()
                    past = moved
                }
            }
    ) {
        val top = targetText.size.height + TargetRoom.toPx()
        val labelRoom = marks.maxOf { it.second.size.height } + TargetRoom.toPx()
        val base = size.height - FloorInset.toPx()
        val tall = base - top - labelRoom
        val line = curve.line
        val peak = curve.heights.max()
        fun x(amount: Double) = ((amount - line.lo) / (line.hi - line.lo)).toFloat() * size.width
        val points = (0 until SpreadPoints).map {
            Offset(x(line.amount(it)), base - (curve.heights[it] / peak).toFloat() * tall)
        }
        fun yAt(x: Float): Float {
            val along = (x / size.width * (SpreadPoints - 1)).coerceIn(0f, SpreadPoints - 1f)
            val below = along.toInt().coerceAtMost(SpreadPoints - 2)
            return points[below].y + (points[below + 1].y - points[below].y) * (along - below)
        }
        val body = Path().apply {
            moveTo(points.first().x, base)
            points.forEach { lineTo(it.x, it.y) }
            lineTo(points.last().x, base)
            close()
        }
        val cut = x(target).coerceIn(0f, size.width)
        clipRect(right = cut) { drawPath(body, under) }
        clipRect(left = cut) { drawPath(body, forecast) }
        // Low, middle and high: a cut in the panel's color through the ridge, its amount over it.
        marks.forEach { (amount, _) ->
            val mx = x(amount)
            drawLine(panel, Offset(mx, base), Offset(mx, yAt(mx)), MarkWidth.toPx())
        }
        // The target under the amounts: one it crosses is written on a patch of the panel.
        val targetLine = listOf(Offset(cut, base), Offset(cut, top - LabelGap.toPx()))
        drawLine(text, targetLine[0], targetLine[1], TargetWidth.toPx())
        if (AmountPrivacy.hides(AmountKind.Mixed)) return@Canvas
        val gap = LabelGap.toPx()
        val labels = marks.map { (amount, label) ->
            val mx = x(amount)
            val left = (mx - label.size.width / 2f).coerceIn(0f, (size.width - label.size.width).coerceAtLeast(0f))
            val over = points.filter { it.x >= left - gap && it.x <= left + label.size.width + gap }
                .minOfOrNull { it.y } ?: yAt(mx)
            ChartLabel(
                point = Offset(mx, over),
                width = label.size.width.toFloat(),
                height = label.size.height.toFloat(),
                gapAbove = MarkGap.toPx(),
                // Never under its point, inside the ridge.
                gapBelow = size.height,
            )
        }
        val room = LabelRoom(plot = Rect(0f, top, size.width, base), datesTop = base, datesBand = 0f, gap = gap)
        placeLabels(labels, lines = listOf(targetLine), room).forEachIndexed { index, placed ->
            drawLabel(marks[index].second, placed, panel)
        }
        val across = (size.width - targetText.size.width).coerceAtLeast(0f)
        drawText(targetText, topLeft = Offset((cut - targetText.size.width / 2f).coerceIn(0f, across), 0f))
    }
}

// The amount at [x] across a canvas [width] px wide that this line spans.
private fun AmountLine.amountAt(x: Float, width: Int): Double = lo + (hi - lo) * (x / width.coerceAtLeast(1))

/** The height of the ridges' and a month's canvas, where they aren't given more. */
internal val AheadChartHeight = 176.dp

/** The room left of the ridges for the months' names. */
internal val NameRoom = 36.dp

/** How far right each month further on stands from the one before. */
internal val RidgeStepX = 24.dp
private val RidgeStepY = 28.dp

// Over the tallest ridge: the months further on, each a step up, and the target's amount.
private val OverRidges = 92.dp
private val FloorInset = 1.dp
private val EdgeWidth = 2.dp
private val TargetWidth = 1.dp
private val MarkWidth = 2.dp
private val WallGap = 4.dp
private val LabelGap = 2.dp
private val MarkGap = 4.dp
private val TargetRoom = 6.dp

// How far toward the panel's color each month further on is.
private val RidgeShades = listOf(0f, 0.3f, 0.55f)
