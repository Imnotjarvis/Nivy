package com.nivy.insights.scene.draw

import com.nivy.insights.scene.ScenePart.Flow.Stream

// Where each piece of a flow goes, in pixels, worked out apart from its drawing.

/** How much room a stream's name takes, its amount under it. */
internal open class LabelSize(val width: Float, val height: Float)

/**
 * What a flow is drawn by.
 *
 * @property node how wide the bar at a stream's start and end is.
 * @property gap how far the ends are from each other, and a label from what it's beside.
 * @property height how tall the flow is, where its labels don't ask for more.
 * @property least how long a stream is at least from a bar to the next, to read as one.
 */
internal class FlowSizes(val node: Float, val gap: Float, val height: Float, val least: Float)

/** The bar where a [stream] starts, ends or splits, from its [x] and [top], and where its label goes. */
internal class FlowNode(
    val stream: Stream,
    val x: Float,
    val top: Float,
    val height: Float,
    val labelX: Float,
    val labelTop: Float,
)

/**
 * What a [stream] runs in, [height] tall all along: from its start at [startTop] to where it's level, at
 * [levelX], with its end at [endTop].
 */
internal class FlowRibbon(
    val stream: Stream,
    val startX: Float,
    val startTop: Float,
    val levelX: Float,
    val endX: Float,
    val endTop: Float,
    val height: Float,
)

/** A flow laid out: its [nodes], in the order of [inOrder], and the [ribbons] between them. */
internal class FlowPlan(val height: Float, val nodes: List<FlowNode>, val ribbons: List<FlowRibbon>)

/** This stream, then each of its parts, each with its own after it. */
internal val Stream.inOrder: List<Stream> get() = listOf(this) + parts.flatMap { it.inOrder }

/**
 * Where a flow of the [whole] goes in the [width], by how much room the label of each stream [inOrder] takes:
 * the whole at the start, what it splits into, and the ends at the other side, each as tall as its amount, or as
 * its label where that's more, so that no two meet. The whole's label is beside its bar, or over it all where
 * the streams would have no room beside it. Null where they have none then either.
 */
internal fun flowPlan(whole: Stream, width: Float, sizes: FlowSizes, labels: List<LabelSize>): FlowPlan? {
    val root = whole.branch(labels.iterator())
    return columnsOf(root, width, sizes)?.let { FlowLayout(root, it, sizes).plan() }
}

// A stream with its label's room, and, once they're known, where its bar goes, [top], and where the room starts
// that it and its parts have to themselves, [from].
private class Branch(val stream: Stream, val label: LabelSize, val parts: List<Branch>) {
    var top = 0f
    var from = 0f

    // Where it ends: in its parts, or in itself when it has none.
    val ends: List<Branch> get() = parts.ifEmpty { listOf(this) }
}

private fun Stream.branch(labels: Iterator<LabelSize>): Branch =
    Branch(this, labels.next(), parts.map { it.branch(labels) })

// Where the bars go across: what the whole splits into at [middle], where some of it splits on, and the ends
// at [end]; and whether the whole's label is [over] it all.
private class Columns(val middle: Float?, val end: Float, val over: Boolean)

private fun columnsOf(whole: Branch, width: Float, sizes: FlowSizes): Columns? = with(sizes) {
    val splitOn = whole.parts.filter { it.parts.isNotEmpty() }
    val end = width - node - gap - whole.parts.flatMap { it.ends }.maxOf { it.label.width }
    // The furthest the middle's bars go, their labels clear of the ends; without any, the ends' own place.
    val furthest = if (splitOn.isEmpty()) end else end - node - gap - splitOn.maxOf { it.label.width } - gap
    val besideLabel = node + gap + whole.label.width + gap
    fun columns(middle: Float, over: Boolean) = Columns(middle.takeIf { splitOn.isNotEmpty() }, end, over)
    when {
        besideLabel <= furthest -> columns(middle = besideLabel, over = false)
        node + least <= furthest -> columns(middle = minOf(furthest, end * MiddleShare), over = true)
        else -> null
    }
}

private class FlowLayout(private val whole: Branch, private val columns: Columns, private val sizes: FlowSizes) {
    private val scale =
        (sizes.height - sizes.gap * (whole.parts.sumOf { it.ends.size } - 1)) / whole.stream.value.value.toFloat()

    private val Branch.tall: Float get() = stream.value.value.toFloat() * scale

    // Where the streams that go straight to their end are level with it: there, when all that splits on is one part
    // above or below them; otherwise already in the middle, or they'd run into what's there.
    private val levelX: Float = whole.parts.partition { it.parts.isEmpty() }.let { (straight, splitOn) ->
        val aside = splitOn.singleOrNull().let { it === whole.parts.first() || it === whole.parts.last() }
        if (straight.isEmpty() || columns.middle == null || aside) columns.end else columns.middle
    }

    private val nodes = mutableListOf<FlowNode>()
    private val ribbons = mutableListOf<FlowRibbon>()

    fun plan(): FlowPlan {
        val head = if (columns.over) whole.label.height + sizes.gap else 0f
        var below = head
        whole.parts.forEach { part -> below = place(part, below) }
        val bottom = below - sizes.gap
        whole.top = head + (bottom - head - whole.tall) / 2
        addWhole()
        var start = whole.top
        whole.parts.forEach { part ->
            add(part, start)
            start += part.tall
        }
        return FlowPlan(bottom, nodes, ribbons)
    }

    // Gives a [part] of the whole and what it splits into their tops, from [top] on: how far down that goes, with
    // the gap to what's next. A part that splits is level with its own.
    private fun place(part: Branch, top: Float): Float {
        part.from = top
        var below = top
        part.ends.forEach { end ->
            val slot = maxOf(end.tall, end.label.height)
            end.top = below + (slot - end.tall) / 2
            below += slot + sizes.gap
        }
        if (part.parts.isEmpty()) return below
        val last = part.ends.last()
        part.top = (part.ends.first().top + last.top + last.tall - part.tall) / 2
        // A long name may take more than the parts do.
        return maxOf(below, top + part.label.height + sizes.gap)
    }

    private fun addWhole() {
        val label = whole.label.height
        val inBar = if (label + sizes.gap * 2 <= whole.tall) sizes.gap else (whole.tall - label) / 2
        nodes += FlowNode(
            stream = whole.stream,
            x = 0f,
            top = whole.top,
            height = whole.tall,
            labelX = if (columns.over) 0f else sizes.node + sizes.gap,
            labelTop = if (columns.over) 0f else (whole.top + inBar).coerceAtLeast(0f),
        )
    }

    // Adds a [part] of the whole, that leaves it at [start], and what it splits into.
    private fun add(part: Branch, start: Float) {
        val middle = columns.middle
        if (middle == null || part.parts.isEmpty()) {
            ribbons += FlowRibbon(part.stream, sizes.node, start, levelX, columns.end, part.top, part.tall)
            addEnd(part)
            return
        }
        // At the top of its bar, clear of the stream that's picked out; level with a bar that's shorter than it.
        val label = part.label.height
        val inBar = if (label + sizes.gap * 2 <= part.tall) sizes.gap else (part.tall - label) / 2
        nodes += FlowNode(
            stream = part.stream,
            x = middle,
            top = part.top,
            height = part.tall,
            labelX = middle + sizes.node + sizes.gap,
            labelTop = (part.top + inBar).coerceAtLeast(part.from),
        )
        var inside = 0f
        part.parts.forEach { end ->
            ribbons += FlowRibbon(
                end.stream, sizes.node, start + inside, middle, middle, part.top + inside, end.tall,
            )
            ribbons += FlowRibbon(
                end.stream, middle + sizes.node, part.top + inside, columns.end, columns.end, end.top, end.tall,
            )
            addEnd(end)
            inside += end.tall
        }
    }

    private fun addEnd(end: Branch) {
        nodes += FlowNode(
            stream = end.stream,
            x = columns.end,
            top = end.top,
            height = end.tall,
            labelX = columns.end + sizes.node + sizes.gap,
            labelTop = end.top + (end.tall - end.label.height) / 2,
        )
    }
}

// How far across to the ends the middle's bars are, where the whole's label isn't what they're beside.
private const val MiddleShare = 0.4f
