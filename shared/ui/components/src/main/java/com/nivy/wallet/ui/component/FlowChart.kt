package com.nivy.wallet.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.contrastOf
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.isDarkColor
import com.nivy.ui.R
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.formatAlways
import com.nivy.wallet.utils.keptAmount
import com.nivy.wallet.utils.unbroken

/** Whether a part of a chart stands out: the one picked, in the accent, or money that stayed, in green. */
enum class Tone {
    Plain,
    Picked,
    Kept,
}

/**
 * What flows in a [FlowChart]: its [label], its [amount] of 0 or more, how it stands out, and the [parts] it
 * splits into in turn, which come to it, to the cent; none where it ends. [income] is whether it's money that
 * came in, and so in green: of the whole alone.
 */
@Immutable
data class FlowStream(
    val label: String,
    val amount: Double,
    val tone: Tone = Tone.Plain,
    val parts: List<FlowStream> = emptyList(),
    val income: Boolean = false,
)

/**
 * Where an amount went, as streams as wide as what they carry: the [whole] at the start, what it splits into, and
 * what those split into in turn, each with its name and its amount. The one picked runs in the accent from end
 * to end, and what stayed in green. Where larger text or longer names leave the streams no room, the same as
 * rows with a bar each. While the app hides amounts of this [kind], the chart leaves them out and keeps their
 * room.
 */
@Composable
fun FlowChart(
    whole: FlowStream,
    currency: String,
    modifier: Modifier = Modifier,
    kind: AmountKind = AmountKind.Mixed,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = constraints.maxWidth
        val labels = remember(whole, currency, width, style, density) {
            whole.inOrder.map { measurer.label(it, currency, style, most = (width * MostName).toInt()) }
        }
        val plan = remember(labels, width) { flowPlan(whole, width.toFloat(), density.flowSizes(), labels) }
        if (plan == null) {
            FlowRows(whole, currency, kind)
        } else {
            Streams(plan, labels, said(whole, currency, kind), hidden = AmountPrivacy.hides(kind))
        }
    }
}

// A stream's name over its amount, as they're drawn.
private class StreamLabel(val name: TextLayoutResult, val amount: TextLayoutResult) : LabelSize(
    width = maxOf(name.widestLine, amount.widestLine),
    height = (name.size.height + amount.size.height).toFloat(),
)

/** How wide the widest word of [text] is in [style], in pixels: the least room it takes unbroken. */
fun TextMeasurer.widestWord(text: String, style: TextStyle): Int =
    text.split(' ', '\n').maxOf { measure(it, style, softWrap = false).size.width }

private val TextLayoutResult.widestLine: Float get() = (0 until lineCount).maxOf { getLineRight(it) }

// A name goes on onto more lines past [most], but where a word of it, or the amount, is wider.
private fun TextMeasurer.label(stream: FlowStream, currency: String, style: TextStyle, most: Int): StreamLabel {
    val bold = style.copy(fontWeight = if (stream.tone == Tone.Picked) FontWeight.Black else FontWeight.ExtraBold)
    // In full also while it's hidden, so that hiding it doesn't move the chart.
    val inFull = "${stream.amount.formatAlways(currency)} $currency".unbroken()
    val amount = measure(inFull, style.copy(fontWeight = FontWeight.Normal), softWrap = false)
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
private fun Streams(plan: FlowPlan, labels: List<StreamLabel>, said: String, hidden: Boolean) {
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
    fun streamOf(stream: FlowStream): Color = when (stream.tone) {
        Tone.Plain -> plain
        Tone.Picked -> picked
        Tone.Kept -> kept
    }

    fun barOf(stream: FlowStream): Color = when {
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
private fun FlowRows(whole: FlowStream, currency: String, kind: AmountKind) {
    Column(Modifier.padding(horizontal = 8.dp)) {
        FlowRow(whole, whole, currency, kind, depth = 0)
        whole.parts.forEach { part ->
            FlowRow(part, whole, currency, kind, depth = 1)
            part.parts.forEach { FlowRow(it, whole, currency, kind, depth = 2) }
        }
    }
}

@Composable
private fun FlowRow(stream: FlowStream, whole: FlowStream, currency: String, kind: AmountKind, depth: Int) {
    val style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface)
    val weight = if (stream.tone == Tone.Picked) FontWeight.Black else FontWeight.Bold
    // Its code goes under its number only where the two don't fit on a line.
    val amount = amountAndCode(stream.amount, currency, kind)
    val color = flowColors().barOf(stream)
    if (depth > 0) Spacer(Modifier.height(12.dp))
    Column(Modifier.padding(start = StepIn * depth).semantics(mergeDescendants = true) {}) {
        EndsLine(
            start = { Text(stream.label, style = style.copy(fontWeight = weight)) },
            end = { Text(amount, style = style.copy(fontWeight = FontWeight.Medium, textAlign = TextAlign.End)) },
        )
        Spacer(Modifier.height(4.dp))
        Canvas(Modifier.fillMaxWidth().height(12.dp)) {
            // As wide for the same amount however far in it is.
            val most = size.width - (StepIn * (DeepestStep - depth)).toPx()
            val wide = maxOf((stream.amount / whole.amount).toFloat() * most, LeastBar.toPx())
            drawRoundRect(color, size = Size(wide, size.height), cornerRadius = CornerRadius(BarRadius.toPx()))
        }
    }
}

// What TalkBack reads: what each amount that splits splits into, a sentence each.
@Composable
@ReadOnlyComposable
private fun said(whole: FlowStream, currency: String, kind: AmountKind): String {
    fun said(stream: FlowStream) = "${stream.label} ${keptAmount(stream.amount, currency, kind)}"
    val splits = whole.inOrder.filter { it.parts.isNotEmpty() }
    val sentences = splits.map { stream ->
        stringResource(R.string.flow_splits, said(stream), stream.parts.map { said(it) }.joinToString())
    }
    return sentences.joinToString(". ")
}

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
