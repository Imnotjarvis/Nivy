package com.nivy.wallet.ui.component

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp

// Where a chart writes its values, in pixels: by their points, apart from each other, off the lines.

/**
 * A value written by its [point], [width] by [height]: over it, [gapAbove] away, when [above] is
 * true, else under it, [gapBelow] away. An [optional] one is left out where it would meet another.
 */
@Immutable
data class ChartLabel(
    val point: Offset,
    val width: Float,
    val height: Float,
    val above: Boolean = true,
    val gapAbove: Float = 0f,
    val gapBelow: Float = 0f,
    val optional: Boolean = false,
)

/** Where a label is written, and whether a [patch] of the panel's color goes behind it, a line still crossing it. */
@Immutable
data class PlacedLabel(val box: Rect, val patch: Boolean)

/**
 * The room labels have: [plot], down to [datesBand] above [datesTop], where the dates under the
 * chart begin. Labels, and a line and a label, come no nearer than [gap].
 */
@Immutable
data class LabelRoom(val plot: Rect, val datesTop: Float, val datesBand: Float, val gap: Float) {
    internal val floor: Float get() = minOf(plot.bottom, datesTop - datesBand)
}

/**
 * Where each of [labels] goes, or null for an optional one left out. Each goes by its point on its
 * own side, else on the other: the first that is inside the room, apart from the labels placed
 * before and clear of the [lines]; else the first inside and apart, with a patch where a line
 * crosses it. Else it's left out when optional, or moved just enough away from those it meets.
 * The labels that stay are placed first, in their order.
 */
fun placeLabels(labels: List<ChartLabel>, lines: List<List<Offset>>, room: LabelRoom): List<PlacedLabel?> {
    val placed = arrayOfNulls<PlacedLabel>(labels.size)
    val taken = mutableListOf<Rect>()
    labels.indices.sortedBy { labels[it].optional }.forEach { index ->
        room.place(labels[index], lines, taken)?.let { box ->
            taken += box
            placed[index] = PlacedLabel(box, room.crosses(box, lines))
        }
    }
    return placed.toList()
}

/**
 * [labels] with those that may be left out marked optional: in each run of labels that would come
 * nearer than the room's gap, side by side, all but the one of the highest of [values] and the [chosen].
 */
fun optionalInRuns(labels: List<ChartLabel>, values: List<Double>, chosen: Int?, room: LabelRoom): List<ChartLabel> {
    val order = labels.indices.sortedBy { labels[it].point.x }
    val runs = mutableListOf(mutableListOf<Int>())
    order.forEach { index ->
        val last = runs.last().lastOrNull()
        if (last != null && !room.near(labels[last].box(room), labels[index].box(room))) runs += mutableListOf<Int>()
        runs.last() += index
    }
    val kept = runs.filter { it.isNotEmpty() }.map { run -> run.maxBy { values[it] } }.toSet() + listOfNotNull(chosen)
    return labels.mapIndexed { index, label -> if (index in kept) label else label.copy(optional = true) }
}

/** The room of a chart's canvas, from [top] to [bottom], the dates under it as [AxisLabels] puts them. */
fun DrawScope.labelRoom(top: Float = 0f, bottom: Float = size.height): LabelRoom = LabelRoom(
    plot = Rect(0f, top, size.width, bottom),
    datesTop = size.height + DatesPadding.toPx(),
    datesBand = DatesBand.toPx(),
    gap = LabelsApart.toPx(),
)

/** Writes [text] where it was [placed], on a patch of [panel] when it has one. */
fun DrawScope.drawLabel(text: TextLayoutResult, placed: PlacedLabel?, panel: Color) {
    if (placed == null) return
    if (placed.patch) {
        val pad = PatchPad.toPx()
        drawRoundRect(
            panel,
            topLeft = Offset(placed.box.left - pad, placed.box.top),
            size = Size(placed.box.width + 2 * pad, placed.box.height),
            cornerRadius = CornerRadius(pad),
        )
    }
    drawText(text, topLeft = placed.box.topLeft)
}

// The label's box on a side of its point, centered on it and kept inside the plot's width.
private fun ChartLabel.box(room: LabelRoom, above: Boolean = this.above): Rect {
    val left = (point.x - width / 2f).coerceIn(room.plot.left, (room.plot.right - width).coerceAtLeast(room.plot.left))
    val top = if (above) point.y - height - gapAbove else point.y + gapBelow
    return Rect(left, top, left + width, top + height)
}

private fun LabelRoom.place(label: ChartLabel, lines: List<List<Offset>>, taken: List<Rect>): Rect? {
    val sides = listOf(label.above, !label.above).map { label.box(this, it) }
    val inside = sides.filter(::holds)
    val apart = inside.filter { box -> taken.none { near(it, box) } }
    return apart.firstOrNull { !crosses(it, lines) }
        ?: apart.firstOrNull()
        ?: if (label.optional) null else moveAway(inside.firstOrNull() ?: clamp(sides.first()), taken)
}

private fun LabelRoom.holds(box: Rect): Boolean = box.top >= plot.top && box.bottom <= floor

private fun LabelRoom.holdsAcross(box: Rect): Boolean = box.left >= plot.left && box.right <= plot.right

// Two boxes nearer than the gap. A box moved to the gap exactly is apart, whatever the rounding.
private fun LabelRoom.near(a: Rect, b: Rect): Boolean {
    val reach = gap - Rounding
    return a.left < b.right + reach && b.left < a.right + reach && a.top < b.bottom + reach && b.top < a.bottom + reach
}

private fun LabelRoom.clamp(box: Rect): Rect =
    box.translate(0f, (plot.top - box.top).coerceAtLeast(0f) + (floor - box.bottom).coerceAtMost(0f))

// The smallest move, across or up and down, that takes [box] the gap away from those it meets.
private fun LabelRoom.moveAway(box: Rect, taken: List<Rect>): Rect {
    if (taken.none { near(it, box) }) return box
    val moves = taken.flatMap { other ->
        listOf(
            Offset(other.left - gap - box.right, 0f),
            Offset(other.right + gap - box.left, 0f),
            Offset(0f, other.top - gap - box.bottom),
            Offset(0f, other.bottom + gap - box.top),
        )
    }.sortedBy { it.getDistance() }.map { box.translate(it) }.filter { holds(it) && holdsAcross(it) }
    return moves.firstOrNull { moved -> taken.none { near(it, moved) } } ?: moves.firstOrNull() ?: box
}

// Whether a segment of the lines comes into the box grown by the gap.
private fun LabelRoom.crosses(box: Rect, lines: List<List<Offset>>): Boolean {
    val grown = box.inflate(gap)
    return lines.any { line -> line.zipWithNext().any { (a, b) -> grown.meets(a, b) } }
}

// Whether the segment from [a] to [b] enters the rectangle: where it comes in is before where it goes out.
private fun Rect.meets(a: Offset, b: Offset): Boolean {
    val dx = b.x - a.x
    val dy = b.y - a.y
    var enter = 0f
    var leave = 1f
    var outside = false
    listOf(-dx to a.x - left, dx to right - a.x, -dy to a.y - top, dy to bottom - a.y).forEach { (p, q) ->
        when {
            p == 0f -> outside = outside || q < 0
            p < 0 -> enter = maxOf(enter, q / p)
            else -> leave = minOf(leave, q / p)
        }
    }
    return !outside && enter <= leave
}

private const val Rounding = 0.01f

// [AxisLabels]' own padding over the dates, and the band above them no label enters.
private val DatesPadding = 8.dp
private val DatesBand = 8.dp
private val LabelsApart = 4.dp
private val PatchPad = 2.dp
