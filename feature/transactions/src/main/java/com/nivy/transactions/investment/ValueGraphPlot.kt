package com.nivy.transactions.investment

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.transactions.AmountAxis
import com.nivy.transactions.amountAxis
import com.nivy.transactions.hidesInvested
import com.nivy.transactions.investedLine
import com.nivy.wallet.ui.component.ShadeAlpha
import com.nivy.wallet.ui.component.chartLine
import com.nivy.wallet.ui.component.heldMarker
import com.nivy.wallet.ui.component.holdPoints
import com.nivy.wallet.ui.component.likelyLine

/**
 * A [graph] of an account's value over the money invested in it, each amount at its time, with the [dates] under
 * it: the part between the two shaded for a gain or a loss, and in grey for the cash that isn't invested. While only
 * some amounts are hidden it's the value's line alone ([hidesInvested]). Without a [graph] its room is left blank.
 *
 * A finger on it holds an update, marked, the one [held] by its place among the graph's; [onHold] is told which, and
 * null once it's let go. The part is wider than its place by the room a dot at the start of the line takes, so that
 * none is cut off as another range takes its place.
 */
@Composable
internal fun ValueGraphPlot(graph: ValueGraph?, dates: GraphDates, held: Int?, onHold: (Int?) -> Unit) {
    val alone = hidesInvested()
    val amounts = graph?.run { if (alone) valueAmounts else valueAmounts + investedAmounts }
    val axis = amountAxis(amounts ?: listOf(0.0), plot = PlotHeight)
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val colors = GraphColors(
        line = MaterialTheme.colorScheme.surface,
        value = Nivy,
        invested = Gray,
        gain = incomeGreen(panel),
        loss = expenseRed(panel),
        panel = panel,
    )
    val places = remember(graph) { graph?.run { updates.map { place(it.time) } }.orEmpty() }
    val currentOnHold by rememberUpdatedState(onHold)
    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(axis.height)
                .holdPoints(places, LocalHapticFeedback.current, before = EdgeRoom, after = axis.strip) {
                    currentOnHold(it)
                }
                .absolutePadding(left = EdgeRoom, right = axis.strip)
                .testTag("value_graph")
        ) {
            if (graph == null) return@Canvas
            axis.draw(this, colors.line)
            with(DrawnGraph(graph, axis, colors, this)) {
                if (!alone) invested()
                value(held)
            }
        }
        // Blank, it has no names for them to stay out of.
        val under = if (graph == null) Modifier else axis.besideNames
        Column(Modifier.absolutePadding(left = EdgeRoom).then(under)) { GraphDateLabels(dates) }
    }
}

/** Reaches [EdgeRoom] past its place on the left, where the [ValueGraphPlot]'s line starts. */
internal fun Modifier.withEdgeRoom(): Modifier = layout { measurable, constraints ->
    val room = EdgeRoom.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = room))
    layout(placeable.width - room, placeable.height) { placeable.place(-room, 0) }
}

/** What the graph is drawn in: the axis' [line]s, its parts, and the [panel] around a held point. */
private class GraphColors(
    val line: Color,
    val value: Color,
    val invested: Color,
    val gain: Color,
    val loss: Color,
    val panel: Color,
)

/** A [graph]'s marks on its [axis], as wide as the [scope] it's drawn in. */
private class DrawnGraph(
    private val graph: ValueGraph,
    private val axis: AmountAxis,
    private val colors: GraphColors,
    private val scope: DrawScope,
) {
    private val valueLine = graph.value.flatMap { it.points }.map(::at)

    private fun at(point: GraphPoint) = Offset(
        x = graph.place(point.time) * scope.size.width,
        y = axis.heightOf(point.amount, scope),
    )

    /** What's under the value's line: the gain or the loss, the cash that isn't invested, and what is, dashed. */
    fun invested() = with(scope) {
        val invested = graph.invested.map(::at)
        val putIn = graph.putIn?.map(::at)
        gainAndLoss(area(valueLine, putIn ?: invested))
        if (putIn != null) {
            // Up to the value where that's lower.
            val underValue = area(valueLine, listOf(Offset(0f, size.height), Offset(size.width, size.height)))
            clipPath(underValue) { drawPath(area(putIn, invested), colors.invested.copy(alpha = ShadeAlpha)) }
        }
        investedLine(invested, colors.invested)
    }

    // The [area] between the value and the money put in, each part of it by whether it was a loss then.
    private fun gainAndLoss(area: Path) = with(scope) {
        fun shade(from: Float, to: Float, color: Color) = clipRect(left = from, right = to) {
            drawPath(area, color.copy(alpha = ShadeAlpha))
        }
        val losses = graph.losses.map { graph.place(it.from) * size.width to graph.place(it.to) * size.width }
        losses.forEach { (from, to) -> shade(from, to, colors.loss) }
        if (graph.gains) {
            val starts = listOf(0f) + losses.map { it.second }
            val ends = losses.map { it.first } + size.width
            starts.zip(ends) { from, to -> if (from < to) shade(from, to, colors.gain) }
        }
    }

    /** The value's line, dotted where no update came for long, with its updates' dots and the one [held] marked. */
    fun value(held: Int?) = with(scope) {
        val (dotted, solid) = graph.value.partition { it.dotted }
        dotted.forEach { likelyLine(it.points.map(::at), colors.value) }
        solid.forEach { chartLine(it.points.map(::at), colors.value) }

        val dots = graph.updates.map { at(GraphPoint(it.time, it.total)) }
        val end = if (graph.endsNow) valueLine.last() else dots.lastOrNull()
        val clear = (EndDot + UpdateDot).toPx()
        dots.zip(dotSizes(dots.map { it.x.toDp() })).forEachIndexed { index, (dot, radius) ->
            val apart = end == null || (dot - end).getDistance() >= clear
            if (apart && index != held) drawCircle(colors.value, radius.toPx(), dot)
        }
        val marked = held?.let(dots::getOrNull)
        if (end != null && end != marked) drawCircle(colors.value, EndDot.toPx(), end)
        if (marked != null) heldMarker(marked, colors.value, colors.panel, colors.invested)
    }
}

// Between a line and [another], both from the graph's start to its end.
private fun area(line: List<Offset>, another: List<Offset>) = Path().apply {
    (line + another.asReversed()).forEachIndexed { index, corner ->
        if (index == 0) moveTo(corner.x, corner.y) else lineTo(corner.x, corner.y)
    }
    close()
}

/**
 * How large the dots of updates this far [across] a graph are, in order: smaller where two come close, and none where
 * they'd run into one another. All those of a crowd are alike, as the nearest two in it need.
 */
internal fun dotSizes(across: List<Dp>): List<Dp> {
    val crowds = across.fold(mutableListOf<MutableList<Dp>>()) { crowds, dot ->
        val crowd = crowds.lastOrNull()?.takeIf { dot - it.last() < CrowdedGap }
        if (crowd != null) crowd.add(dot) else crowds.add(mutableListOf(dot))
        crowds
    }
    return crowds.flatMap { crowd ->
        val nearest = crowd.zipWithNext { one, next -> next - one }.minOrNull()
        val size = when {
            nearest == null -> UpdateDot
            nearest >= LeastGap -> CrowdedDot
            else -> 0.dp
        }
        List(crowd.size) { size }
    }
}

private val PlotHeight = 160.dp

// The dots' radiuses, and how near two of them come before they're smaller, or gone.
private val EndDot = 6.dp
private val UpdateDot = 3.dp
private val CrowdedDot = 2.5.dp
private val CrowdedGap = 8.dp
private val LeastGap = 4.5.dp

// As much as a held update's mark reaches past the graph's start, and more than any dot does.
private val EdgeRoom = 8.dp
