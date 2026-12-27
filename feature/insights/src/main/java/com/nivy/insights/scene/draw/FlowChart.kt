package com.nivy.insights.scene.draw

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.contrastOf
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.isDarkColor
import com.nivy.insights.scene.ScenePart.Flow
import com.nivy.insights.scene.ScenePart.Flow.Stream
import com.nivy.insights.scene.Tone
import com.nivy.ui.R
import com.nivy.wallet.ui.component.EndsLine
import com.nivy.wallet.utils.AmountPrivacy

/**
 * Where an amount went, as streams as wide as what they carry: the whole at the start, what it splits into, and
 * what those split into in turn, each with its name and its amount. The one the answer is about runs in the
 * accent from end to end, and what stayed in green. Where larger text or longer names leave the streams no
 * room, the same as rows with a bar each. While the app hides amounts, the chart leaves them out and keeps
 * their room.
 */
@Composable
internal fun FlowChart(flow: Flow, currency: String) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = constraints.maxWidth
        val labels = remember(flow, currency, width, style, density) {
            flow.whole.inOrder.map { measurer.label(it, currency, style, most = (width * MostName).toInt()) }
        }
        val plan = remember(labels, width) { flowPlan(flow.whole, width.toFloat(), density.flowSizes(), labels) }
        if (plan == null) FlowRows(flow.whole) else Streams(plan, labels, said(flow.whole))
    }
}

// A stream's name over its amount, as they're drawn.
private class StreamLabel(val name: TextLayoutResult, val amount: TextLayoutResult) : LabelSize(
    width = maxOf(name.widestLine, amount.widestLine),
    height = (name.size.height + amount.size.height).toFloat(),
)

private val TextLayoutResult.widestLine: Float get() = (0 until lineCount).maxOf { getLineRight(it) }

// A name goes on onto more lines past [most], but where a word of it, or the amount, is wider.
private fun TextMeasurer.label(stream: Stream, currency: String, style: TextStyle, most: Int): StreamLabel {
    val bold = style.copy(fontWeight = if (stream.tone == Tone.Picked) FontWeight.Black else FontWeight.ExtraBold)
    val amount = measure(stream.value.inFull(currency), style.copy(fontWeight = FontWeight.Normal), softWrap = false)
    val room = maxOf(most, amount.size.width, widestWord(stream.label, bold))
    return StreamLabel(measure(stream.label, bold, constraints = Constraints(maxWidth = room)), amount)
}

private fun Density.flowSizes() = FlowSizes(
    node = 8.dp.toPx(),
    gap = 8.dp.toPx(),
    height = 272.dp.toPx(),
    least = 32.dp.toPx(),
)

@Composable
private fun Streams(plan: FlowPlan, labels: List<StreamLabel>, said: String) {
    val hidden = AmountPrivacy.hidden
    val colors = flowColors()
    // The one picked out goes over the others where they cross.
    val ribbons = remember(plan) { plan.ribbons.sortedBy { it.stream.tone == Tone.Picked }.map { it to it.path() } }
    val height = with(LocalDensity.current) { plan.height.toDp() }
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = said },
    ) {
        ribbons.forEach { (ribbon, path) -> drawPath(path, colors.streamOf(ribbon.stream)) }
        plan.nodes.forEach { node ->
            val tall = maxOf(node.height, LeastBar.toPx())
            drawRoundRect(
                color = colors.barOf(node.stream),
                topLeft = Offset(node.x, node.top - (tall - node.height) / 2),
                size = Size(NodeWidth.toPx(), tall),
                cornerRadius = CornerRadius(BarRadius.toPx()),
            )
        }
        plan.nodes.zip(labels) { node, label ->
            drawText(label.name, topLeft = Offset(node.labelX, node.labelTop))
            if (!hidden) {
                drawText(label.amount, topLeft = Offset(node.labelX, node.labelTop + label.name.size.height))
            }
        }
    }
}

private fun FlowRibbon.path() = Path().apply {
    val middle = (startX + levelX) / 2
    moveTo(startX, startTop)
    cubicTo(middle, startTop, middle, endTop, levelX, endTop)
    lineTo(endX, endTop)
    lineTo(endX, endTop + height)
    lineTo(levelX, endTop + height)
    cubicTo(middle, endTop + height, middle, startTop + height, startX, startTop + height)
    close()
}

// What the streams and their bars are drawn in: a stream light enough for a label to read on it.
private class FlowColors(
    private val ink: Color,
    private val plain: Color,
    private val accent: Color,
    private val picked: Color,
    private val green: Color,
    private val kept: Color,
) {
    fun streamOf(stream: Stream): Color = when (stream.tone) {
        Tone.Plain -> plain
        Tone.Picked -> picked
        Tone.Kept -> kept
    }

    fun barOf(stream: Stream): Color = when {
        stream.tone == Tone.Picked -> accent
        stream.tone == Tone.Kept || stream.income -> green
        else -> ink
    }
}

@Composable
private fun flowColors(): FlowColors {
    val ink = MaterialTheme.colorScheme.onSurface
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val accent = Nivy
    val green = incomeGreen(panel)
    return remember(ink, panel, accent, green) {
        val dark = isDarkColor(panel)
        FlowColors(
            ink = ink,
            plain = ink.copy(alpha = if (dark) PlainOnDark else PlainOnLight),
            accent = accent,
            picked = accent.under(ink, panel, most = if (dark) PickedOnDark else PickedOnLight),
            green = green,
            kept = green.copy(alpha = KeptAlpha),
        )
    }
}

// This color on the [panel], as strong as [most], or as strong as still lets a label in [ink] be read on it: the
// lighter accents of dark mode, white among them, wouldn't.
private fun Color.under(ink: Color, panel: Color, most: Float): Color =
    generateSequence(most) { it - AlphaStep }
        .map { copy(alpha = it.coerceAtLeast(0f)) }
        .first { it.alpha == 0f || contrastOf(ink, it.compositeOver(panel)) >= Readable }

// The whole, then what it splits into, each with its own a step further in under it, all on one scale.
@Composable
private fun FlowRows(whole: Stream) {
    Column(Modifier.padding(horizontal = 8.dp)) {
        FlowRow(whole, whole, depth = 0)
        whole.parts.forEach { part ->
            FlowRow(part, whole, depth = 1)
            part.parts.forEach { FlowRow(it, whole, depth = 2) }
        }
    }
}

@Composable
private fun FlowRow(stream: Stream, whole: Stream, depth: Int) {
    val color = flowColors().barOf(stream)
    if (depth > 0) Spacer(Modifier.height(12.dp))
    Column(Modifier.padding(start = StepIn * depth).semantics(mergeDescendants = true) {}) {
        EndsLine(
            start = { RowName(stream.label, picked = stream.tone == Tone.Picked) },
            end = { RowAmount(stream.value.written) },
        )
        Spacer(Modifier.height(4.dp))
        Canvas(Modifier.fillMaxWidth().height(12.dp)) {
            // As wide for the same amount however far in it is.
            val most = size.width - (StepIn * (DeepestStep - depth)).toPx()
            val wide = maxOf((stream.value.value / whole.value.value).toFloat() * most, LeastBar.toPx())
            drawRoundRect(color, size = Size(wide, size.height), cornerRadius = CornerRadius(BarRadius.toPx()))
        }
    }
}

// What TalkBack reads: what each amount that splits splits into, a sentence each.
@Composable
@ReadOnlyComposable
private fun said(whole: Stream): String {
    val splits = whole.inOrder.filter { it.parts.isNotEmpty() }
    val sentences = splits.map { stream ->
        stringResource(R.string.insights_flow_splits, stream.said, stream.parts.joinToString { it.said })
    }
    return sentences.joinToString(". ")
}

private val Stream.said: String get() = "$label ${value.written}"

private const val PlainOnLight = 0.10f
private const val PlainOnDark = 0.16f
private const val PickedOnLight = 0.42f
private const val PickedOnDark = 0.55f
private const val KeptAlpha = 0.34f
private const val AlphaStep = 0.05f

// The least contrast of text this small with what's behind it.
private const val Readable = 4.5

// The widest a name goes, of the chart, before it goes on onto another line.
private const val MostName = 0.36f

private val NodeWidth = 8.dp
private val BarRadius = 3.dp

// What an amount too small to be seen is still drawn as.
private val LeastBar = 2.dp

// How far in each step of the rows goes, and how many there are: the whole, its parts, and theirs.
private val StepIn = 8.dp
private const val DeepestStep = 2
