package com.nivy.insights.a2ui

import androidx.a2ui.compose.runtime.A2uiComponentProperties
import androidx.a2ui.compose.runtime.A2uiComponentScope
import androidx.a2ui.compose.runtime.A2uiProperty
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.isDarkColor

private object FlowProps {
    val label = A2uiProperty.string("label", required = true, description = "What it is, in 1 to 3 words")
    val value = A2uiProperty.string("value", required = true, description = "Its amount, one placeholder")
    val from = A2uiProperty.string("from", description = "The label of the part it comes out of; none for the whole's own")
    val tone = A2uiProperty.stringEnum(
        "tone",
        listOf("plain", "picked", "kept"),
        defaultValue = "plain",
        description = "picked: the one the answer is about, once at most; kept: money that stayed",
    )
    val whole = A2uiProperty.nestedObject(
        "whole",
        listOf(label, value),
        required = true,
        isAdditionalPropertiesAllowed = false,
    )
    val parts = A2uiProperty.nestedObjectList(
        "parts",
        listOf(label, value, from, tone),
        required = true,
        minItems = 2,
        maxItems = 9,
        isAdditionalPropertiesAllowed = false,
    )
}

/** A part of a flow: its amount, and the part it comes out of. */
private class Stream(
    val label: String,
    val value: Double,
    val written: String,
    val from: String?,
    val tone: String,
    var parts: List<Stream> = emptyList(),
)

/**
 * Where an amount went, as streams as wide as what they carry: the whole at the start, what it splits into,
 * and what those split into in turn, each end named with its amount. The one the answer is about runs in the
 * accent from end to end, and what stayed in green.
 */
internal object FlowPart : Part(
    name = "Flow",
    description = "Where an amount went, as streams as wide as what they carry: the whole splits into parts, and a " +
        "part into parts of its own. The parts of the same thing add up to it, the rest named as one more part.",
    properties = listOf(FlowProps.whole, FlowProps.parts),
) {
    override fun holds(properties: A2uiComponentProperties, scene: SceneWords): Boolean {
        val whole = scene.amount(properties[FlowProps.whole]?.get(FlowProps.value)) ?: return false
        val streams = properties[FlowProps.parts].orEmpty().map { part ->
            val value = scene.amount(part[FlowProps.value])?.takeIf { it >= 0 } ?: return false
            Triple(scene.words(part[FlowProps.label]), scene.words(part[FlowProps.from]), value)
        }
        val labels = streams.map { it.first }.toSet()
        return addsUp(whole, streams.filter { it.second !in labels }.map { it.third }) && streams.all { (label, _, value) ->
            val parts = streams.filter { it.second == label }.map { it.third }
            parts.isEmpty() || addsUp(value, parts)
        }
    }

    @Composable
    override fun A2uiComponentScope.Drawn(properties: A2uiComponentProperties, modifier: Modifier) {
        val scene = LocalSceneWords.current
        if (!holds(properties, scene)) return
        val whole = properties[FlowProps.whole] ?: return
        val streams = properties[FlowProps.parts].orEmpty().mapNotNull { part ->
            val value = scene.value(part[FlowProps.value]) ?: return@mapNotNull null
            Stream(
                label = scene.words(part[FlowProps.label]).orEmpty(),
                value = value.value,
                written = value.written,
                from = scene.words(part[FlowProps.from]),
                tone = part[FlowProps.tone] ?: "plain",
            )
        }
        val total = scene.value(whole[FlowProps.value]) ?: return
        val firsts = streams.filter { it.from == null || streams.none { other -> other.label == it.from } }
        streams.forEach { stream -> stream.parts = streams.filter { it.from == stream.label } }
        FlowChart(
            Stream(
                label = scene.words(whole[FlowProps.label]).orEmpty(),
                value = total.value,
                written = total.written,
                from = null,
                // Green is money that came in, and nothing else: the id says whether it's that.
                tone = if (whole[FlowProps.value].orEmpty().startsWith("{income")) "income" else "plain",
                parts = firsts,
            ),
        )
    }
}

@Composable
private fun FlowChart(whole: Stream) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface)
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val dark = isDarkColor(panel)
    val density = LocalDensity.current
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .semantics { contentDescription = whole.read() },
    ) {
        val width = constraints.maxWidth.toFloat()
        val plan = with(density) {
            FlowPlan(
                whole = whole,
                width = width,
                node = NodeWidth.toPx(),
                gap = LeafGap.toPx(),
                labelGap = LabelGap.toPx(),
                fullHeight = FlowHeight.toPx(),
                name = { measurer.measure(it.label, style.bold(it.tone == "picked"), constraints = Constraints(maxWidth = (width * MostLabel).toInt())) },
                amount = { measurer.measure(it.written, style.copy(fontWeight = FontWeight.Normal), softWrap = false) },
            )
        }
        Canvas(Modifier.fillMaxWidth().height(with(density) { plan.height.toDp() })) {
            val plainStream = ink.copy(alpha = if (dark) PlainOnDark else PlainOnLight)
            fun streamOf(tone: String): Color = when (tone) {
                "picked" -> Nivy.copy(alpha = if (dark) PickedOnDark else PickedOnLight)
                "kept" -> incomeGreen(panel).copy(alpha = KeptAlpha)
                else -> plainStream
            }
            fun nodeOf(tone: String): Color = when (tone) {
                "picked" -> Nivy
                "kept", "income" -> incomeGreen(panel)
                else -> ink
            }
            plan.streams.sortedBy { it.stream.tone == "picked" }.forEach { ribbon(it, streamOf(it.stream.tone)) }
            plan.nodes.forEach { node ->
                drawRoundRect(
                    nodeOf(node.stream.tone),
                    topLeft = Offset(node.x, node.y),
                    size = Size(plan.node, node.height.coerceAtLeast(2.dp.toPx())),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
            }
            plan.nodes.forEach { node ->
                drawText(node.name, topLeft = Offset(node.textX, node.textY))
                drawText(node.amount, topLeft = Offset(node.textX, node.textY + node.name.size.height))
            }
        }
    }
}

private fun TextStyle.bold(more: Boolean) = copy(fontWeight = if (more) FontWeight.Black else FontWeight.ExtraBold)

// A stream from one edge to the next, as wide at both ends: [y0] at the start, [y1] at the end.
private class Ribbon(val stream: Stream, val x0: Float, val y0: Float, val x1: Float, val y1: Float, val height: Float)

private class Node(
    val stream: Stream,
    val x: Float,
    val y: Float,
    val height: Float,
    val name: TextLayoutResult,
    val amount: TextLayoutResult,
    val textX: Float,
    val textY: Float,
)

/** Where each node, stream and label of a flow goes, in pixels: the ends' labels never meet, nor are cut. */
private class FlowPlan(
    whole: Stream,
    width: Float,
    val node: Float,
    gap: Float,
    labelGap: Float,
    fullHeight: Float,
    name: (Stream) -> TextLayoutResult,
    amount: (Stream) -> TextLayoutResult,
) {
    val streams = mutableListOf<Ribbon>()
    val nodes = mutableListOf<Node>()
    val height: Float

    init {
        val leaves = whole.leaves()
        val names = (leaves + whole.parts + whole).associateWith(name)
        val amounts = (leaves + whole.parts + whole).associateWith(amount)
        fun textWidth(stream: Stream) = maxOf(names.getValue(stream).size.width, amounts.getValue(stream).size.width)
        fun textHeight(stream: Stream) = names.getValue(stream).size.height + amounts.getValue(stream).size.height
        val scale = (fullHeight - gap * (leaves.size - 1)) / whole.value.toFloat()
        val endX = width - leaves.maxOf(::textWidth) - labelGap - node
        // Where larger text leaves the middle no room, the whole runs straight to the ends, and where it leaves
        // the whole none, its label goes over the streams.
        val middle = whole.parts.filter { it.parts.isNotEmpty() }
        val wholeOver = node + labelGap + textWidth(whole) + labelGap > endX
        val overEnds = node + labelGap + textWidth(whole) + labelGap
        val splits = middle.isNotEmpty() && overEnds + node + labelGap + middle.maxOf(::textWidth) + labelGap <= endX
        val midX = if (splits) overEnds else endX
        val head = if (wholeOver) textHeight(whole) + labelGap else 0f

        // The ends, from the top, each as tall as its amount or its label, whichever is more.
        val at = mutableMapOf<Stream, Float>()
        var y = head
        leaves.forEach { leaf ->
            val tall = maxOf(leaf.value.toFloat() * scale, textHeight(leaf).toFloat())
            at[leaf] = y + (tall - leaf.value.toFloat() * scale) / 2
            y += tall + gap
        }
        height = y - gap
        // What splits on goes level with its parts, and the whole with everything.
        whole.parts.filter { it.parts.isNotEmpty() }.forEach { part ->
            val top = at.getValue(part.parts.first())
            val bottom = part.parts.last().let { at.getValue(it) + it.value.toFloat() * scale }
            at[part] = (top + bottom - part.value.toFloat() * scale) / 2
        }
        at[whole] = head + (height - head - whole.value.toFloat() * scale) / 2

        // An end's label is level with it; the others' are at their top, clear of the stream picked out.
        fun add(stream: Stream, x: Float) {
            val top = at.getValue(stream)
            val tall = stream.value.toFloat() * scale
            nodes += Node(
                stream, x, top, tall, names.getValue(stream), amounts.getValue(stream),
                textX = if (stream === whole && wholeOver) 0f else x + node + labelGap,
                textY = when {
                    stream === whole && wholeOver -> 0f
                    x == endX -> top + (tall - textHeight(stream)) / 2
                    else -> top + labelGap
                },
            )
        }
        add(whole, 0f)
        var out = at.getValue(whole)
        whole.parts.forEach { part ->
            val tall = part.value.toFloat() * scale
            if (part.parts.isNotEmpty() && !splits) {
                var inside = 0f
                part.parts.forEach { leaf ->
                    val leafTall = leaf.value.toFloat() * scale
                    streams += Ribbon(leaf, node, out + inside, endX, at.getValue(leaf), leafTall)
                    add(leaf, endX)
                    inside += leafTall
                }
            } else if (part.parts.isEmpty()) {
                streams += Ribbon(part, node, out, endX, at.getValue(part), tall)
                add(part, endX)
            } else {
                var inside = 0f
                part.parts.forEach { leaf ->
                    val leafTall = leaf.value.toFloat() * scale
                    streams += Ribbon(leaf, node, out + inside, midX, at.getValue(part) + inside, leafTall)
                    streams += Ribbon(leaf, midX + node, at.getValue(part) + inside, endX, at.getValue(leaf), leafTall)
                    add(leaf, endX)
                    inside += leafTall
                }
                add(part, midX)
            }
            out += tall
        }
    }
}

private fun Stream.leaves(): List<Stream> = parts.flatMap { it.parts.ifEmpty { listOf(it) } }

private fun DrawScope.ribbon(ribbon: Ribbon, color: Color) = with(ribbon) {
    val middle = (x0 + x1) / 2
    val path = Path().apply {
        moveTo(x0, y0)
        cubicTo(middle, y0, middle, y1, x1, y1)
        lineTo(x1, y1 + height)
        cubicTo(middle, y1 + height, middle, y0 + height, x0, y0 + height)
        close()
    }
    drawPath(path, color)
}

// What TalkBack reads of it.
private fun Stream.read(): String =
    "$label $written: " + parts.joinToString { part ->
        "${part.label} ${part.written}" + if (part.parts.isEmpty()) "" else " (${part.parts.joinToString { "${it.label} ${it.written}" }})"
    }

private val NodeWidth = 8.dp
private val LeafGap = 8.dp
private val LabelGap = 8.dp
private val FlowHeight = 272.dp

// The widest a name goes before it goes on onto another line.
private const val MostLabel = 0.36f
private const val PlainOnLight = 0.10f
private const val PlainOnDark = 0.16f
private const val PickedOnLight = 0.42f
private const val PickedOnDark = 0.55f
private const val KeptAlpha = 0.34f
