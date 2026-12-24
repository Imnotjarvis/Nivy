package com.nivy.insights.a2ui

import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.a2ui.compose.runtime.A2uiComponentProperties
import androidx.a2ui.compose.runtime.A2uiComponentScope
import androidx.a2ui.compose.runtime.A2uiProperty
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.incomeGreen
import com.nivy.insights.answer.savedAmount
import com.nivy.wallet.ui.component.EndsLine
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendMark
import com.nivy.wallet.ui.theme.components.NivySlider
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private object ItemProps {
    val label = A2uiProperty.string("label", required = true, description = "1 to 3 words, or a bucket's name")
    val value = A2uiProperty.string("value", required = true, description = "One placeholder")
    val note = A2uiProperty.string("note", description = "A short grey line, as what it was before")
    val tone = A2uiProperty.stringEnum(
        "tone",
        listOf("plain", "picked", "kept"),
        defaultValue = "plain",
        description = "picked: the one the answer is about, once at most; kept: money that stayed",
    )
    val items = A2uiProperty.nestedObjectList(
        "items",
        listOf(label, value, note),
        required = true,
        minItems = 1,
        maxItems = 3,
        isAdditionalPropertiesAllowed = false,
    )
}

/** One figure, big, or two or three side by side, each with its label over it. */
internal object FigurePart : Part(
    name = "Figures",
    description = "One figure, big, or 2 or 3 side by side, each its label over it and a grey note under it.",
    properties = listOf(ItemProps.items),
) {
    override fun holds(properties: A2uiComponentProperties, scene: SceneWords): Boolean =
        properties[ItemProps.items].orEmpty().all { scene.value(it[ItemProps.value]) != null }

    @Composable
    override fun A2uiComponentScope.Drawn(properties: A2uiComponentProperties, modifier: Modifier) {
        val scene = LocalSceneWords.current
        if (!holds(properties, scene)) return
        val items = properties[ItemProps.items].orEmpty()
        val type = MaterialTheme.typography
        val ink = MaterialTheme.colorScheme.onSurface
        val big = (if (items.size == 1) type.headlineMedium else type.titleLarge).copy(color = ink, fontWeight = FontWeight.Bold)
        val small = type.labelMedium.copy(color = Gray)
        val written = items.map { scene.value(it[ItemProps.value])?.written.orEmpty() }
        val measurer = rememberTextMeasurer()
        BoxWithConstraints(modifier.padding(horizontal = 8.dp)) {
            val between = with(LocalDensity.current) { 16.dp.roundToPx() }
            val column = (constraints.maxWidth - between * (items.size - 1)) / items.size.coerceAtLeast(1)
            if (written.all { measurer.measure(it, big).size.width <= column }) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items.forEachIndexed { index, item ->
                        Column(Modifier.weight(1f)) {
                            Text(scene.words(item[ItemProps.label]).orEmpty(), style = small)
                            Text(written[index], style = big)
                            Note(scene.words(item[ItemProps.note]))
                        }
                    }
                }
            } else {
                // An amount is never broken or made smaller to fit: one under the other instead.
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    items.forEachIndexed { index, item ->
                        Column {
                            Text(scene.words(item[ItemProps.label]).orEmpty(), style = small)
                            Text(written[index], style = big)
                            Note(scene.words(item[ItemProps.note]))
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Note(words: String?) {
        val style = MaterialTheme.typography.labelMedium.copy(color = Gray, fontWeight = FontWeight.Normal)
        if (words != null) Text(words, style = style)
    }
}

private object HundredProps {
    val whole = A2uiProperty.string("whole", required = true, description = "The amount the parts are of, one placeholder")
    val parts = A2uiProperty.nestedObjectList(
        "parts",
        listOf(ItemProps.label, ItemProps.value, ItemProps.tone),
        required = true,
        minItems = 2,
        maxItems = 5,
        isAdditionalPropertiesAllowed = false,
    )
}

/** What each hundred of an amount went on, a square for each unit of the currency. */
internal object HundredPart : Part(
    name = "Hundred",
    description = "Of every 100 of an amount, how many went on each part: a hundred squares, coloured by part.",
    properties = listOf(HundredProps.whole, HundredProps.parts),
) {
    // Of a hundred, the parts may leave some over, drawn as nothing's; never more than there is.
    override fun holds(properties: A2uiComponentProperties, scene: SceneWords): Boolean {
        val whole = scene.amount(properties[HundredProps.whole])?.takeIf { it > 0 } ?: return false
        val parts = properties[HundredProps.parts].orEmpty().map { part ->
            scene.amount(part[ItemProps.value])?.takeIf { it >= 0 } ?: return false
        }
        return parts.sum() < whole + 0.01
    }

    @Composable
    override fun A2uiComponentScope.Drawn(properties: A2uiComponentProperties, modifier: Modifier) {
        val scene = LocalSceneWords.current
        if (!holds(properties, scene)) return
        val whole = scene.amount(properties[HundredProps.whole])?.takeIf { it > 0 } ?: return
        val parts = properties[HundredProps.parts].orEmpty().mapNotNull { part ->
            val value = scene.value(part[ItemProps.value]) ?: return@mapNotNull null
            Triple(scene.words(part[ItemProps.label]).orEmpty(), value, part[ItemProps.tone] ?: "plain")
        }
        val panel = MaterialTheme.colorScheme.surfaceVariant
        val ink = MaterialTheme.colorScheme.onSurface
        var plain = 0
        val colors = parts.map { (_, _, tone) ->
            when (tone) {
                "picked" -> Nivy
                "kept" -> incomeGreen(panel)
                else -> lerp(ink, panel, PlainTones[plain++ % PlainTones.size])
            }
        }
        val counts = ofHundred(parts.map { it.second.value / whole })
        Column(modifier) {
            Squares(counts, colors)
            Spacer(Modifier.height(16.dp))
            parts.forEachIndexed { index, (label, value, tone) ->
                if (index > 0) Spacer(Modifier.height(12.dp))
                HundredRow(
                    label = label,
                    amount = value.written,
                    share = "${counts[index]} of every 100 ${scene.currency}",
                    color = colors[index],
                    picked = tone == "picked",
                )
            }
        }
    }

    // Neighbours are far apart, as they touch and there may be no accent to tell them by.
    private val PlainTones = listOf(0.42f, 0.2f, 0.54f, 0.05f, 0.32f)
}

@Composable
private fun HundredRow(label: String, amount: String, share: String, color: Color, picked: Boolean) {
    val type = MaterialTheme.typography
    val ink = MaterialTheme.colorScheme.onSurface
    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(12.dp)) { drawRoundRect(color, cornerRadius = CornerRadius(3.dp.toPx())) }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            EndsLine(
                start = {
                    Text(label, style = type.bodyMedium.copy(color = ink, fontWeight = if (picked) FontWeight.ExtraBold else FontWeight.Bold))
                },
                end = { Text(amount, style = type.bodyMedium.copy(color = ink)) },
            )
            Text(share, style = type.labelSmall.copy(color = Gray, fontWeight = FontWeight.Normal))
        }
    }
}

@Composable
private fun Squares(counts: List<Int>, colors: List<Color>) {
    val rest = Gray
    Canvas(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(SquaresHeight),
    ) {
        val gap = 4.dp.toPx()
        val side = minOf((size.width - gap * (Across - 1)) / Across, (size.height - gap * (Down - 1)) / Down)
        val gapAcross = (size.width - side * Across) / (Across - 1)
        repeat(Hundred) { index ->
            // Down each column, so that a part stays together.
            val place = Offset((index / Down) * (side + gapAcross), (index % Down) * (side + gap))
            var left = index
            val part = counts.indexOfFirst { count -> (left < count).also { left -= count } }
            if (part >= 0) {
                drawRoundRect(colors[part], place, Size(side, side), CornerRadius(3.dp.toPx()))
            } else {
                val edge = 1.dp.toPx()
                drawRoundRect(
                    rest,
                    place + Offset(edge / 2, edge / 2),
                    Size(side - edge, side - edge),
                    CornerRadius(3.dp.toPx()),
                    style = Stroke(edge),
                )
            }
        }
    }
}

// Shares as whole parts of a hundred that come to what the shares come to: rounded down, then one more for
// those that lost the most by it.
private fun ofHundred(shares: List<Double>): List<Int> {
    val exact = shares.map { it * Hundred }
    val counts = exact.map { floor(it).toInt() }.toMutableList()
    val left = exact.sum().roundToInt() - counts.sum()
    exact.indices.sortedByDescending { exact[it] - floor(exact[it]) }.take(left).forEach { counts[it]++ }
    return counts
}

private object CompareProps {
    val before = A2uiProperty.string("before", required = true, description = "What the first amounts are of, as {2026-10}")
    val after = A2uiProperty.string("after", required = true, description = "What the second ones are of")
    val was = A2uiProperty.string("was", required = true, description = "The amount before, one placeholder")
    val now = A2uiProperty.string("now", required = true, description = "The amount after, one placeholder")
    val rows = A2uiProperty.nestedObjectList(
        "rows",
        listOf(ItemProps.label, was, now, ItemProps.tone),
        required = true,
        minItems = 2,
        maxItems = 6,
        isAdditionalPropertiesAllowed = false,
    )
}

/** How several amounts moved between two times: what each was, and what was added to it or taken off. */
internal object ComparePart : Part(
    name = "Compare",
    description = "How several amounts moved between two times, on one scale: what each was, what was added to it or taken " +
        "off, and by how much. For what changed the most.",
    properties = listOf(CompareProps.before, CompareProps.after, CompareProps.rows),
) {
    override fun holds(properties: A2uiComponentProperties, scene: SceneWords): Boolean =
        properties[CompareProps.rows].orEmpty().all { row ->
            listOf(CompareProps.was, CompareProps.now).all { scene.amount(row[it])?.let { amount -> amount >= 0 } == true }
        }

    @Composable
    override fun A2uiComponentScope.Drawn(properties: A2uiComponentProperties, modifier: Modifier) {
        val scene = LocalSceneWords.current
        if (!holds(properties, scene)) return
        val rows = properties[CompareProps.rows].orEmpty().mapNotNull { row ->
            val was = scene.amount(row[CompareProps.was]) ?: return@mapNotNull null
            val now = scene.amount(row[CompareProps.now]) ?: return@mapNotNull null
            Moved(scene.words(row[ItemProps.label]).orEmpty(), was, now, row[ItemProps.tone] == "picked")
        }
        val most = rows.maxOfOrNull { maxOf(it.was, it.now) }?.takeIf { it > 0 } ?: return
        Column(modifier) {
            val before = scene.words(properties[CompareProps.before]).orEmpty()
            val after = scene.words(properties[CompareProps.after]).orEmpty()
            val ink = MaterialTheme.colorScheme.onSurface
            FlowRow(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LegendDot(ink.copy(alpha = WasAlpha), before)
                if (rows.any { it.now > it.was }) LegendDot(rows.inkOf { it.now > it.was }, "More in $after")
                if (rows.any { it.now < it.was }) LegendDot(rows.inkOf { it.now < it.was }, "Less in $after", mark = LegendMark.Outlined)
            }
            rows.forEach { row ->
                Spacer(Modifier.height(16.dp))
                MovedRow(row, most, scene.currency)
            }
        }
    }
}

private class Moved(val label: String, val was: Double, val now: Double, val picked: Boolean)

// The colour the key has for the rows that moved [way]: the accent when the one picked out is the only one.
@Composable
private fun List<Moved>.inkOf(way: (Moved) -> Boolean): Color =
    if (filter(way).all { it.picked }) Nivy else MaterialTheme.colorScheme.onSurface

@Composable
private fun MovedRow(row: Moved, most: Double, currency: String) {
    val type = MaterialTheme.typography
    val ink = MaterialTheme.colorScheme.onSurface
    val color = if (row.picked) Nivy else ink
    val change = row.now - row.was
    val moved = savedAmount(abs(change), currency).written
    Column(Modifier.padding(horizontal = 8.dp)) {
        EndsLine(
            start = { Text(row.label, style = type.bodyMedium.copy(color = ink, fontWeight = FontWeight.Bold)) },
            end = {
                Text(
                    text = if (change == 0.0) "The same" else (if (change > 0) "+" else "-") + moved,
                    style = type.bodyMedium.copy(color = ink),
                )
            },
        )
        Spacer(Modifier.height(8.dp))
        Canvas(Modifier.fillMaxWidth().height(12.dp)) {
            fun x(value: Double) = (value / most).toFloat() * size.width
            val least = LeastChange.toPx()
            val kept = x(minOf(row.was, row.now))
            val moved = if (change == 0.0) 0f else (x(maxOf(row.was, row.now)) - kept).coerceAtLeast(least)
            val gap = if (moved > 0f) 2.dp.toPx() else 0f
            val from = minOf(kept, size.width - moved)
            val round = CornerRadius(3.dp.toPx())
            drawRoundRect(ink.copy(alpha = WasAlpha), size = Size((from - gap).coerceAtLeast(0f), size.height), cornerRadius = round)
            if (change > 0) {
                drawRoundRect(color, Offset(from, 0f), Size(moved, size.height), round)
            } else if (change < 0) {
                val edge = 1.5.dp.toPx()
                drawRoundRect(
                    color,
                    Offset(from + edge / 2, edge / 2),
                    Size(moved - edge, size.height - edge),
                    round,
                    style = Stroke(edge),
                )
            }
        }
    }
}

// What an amount was, light enough for what changed to stand on it, and the least a change is drawn as.
private const val WasAlpha = 0.3f
private val LeastChange = 4.dp

private object SliderProps {
    val label = A2uiProperty.string("label", required = true, description = "What it sets, as Shopping a month")
    val most = A2uiProperty.string("most", required = true, description = "The top of it, an amount, one placeholder")
    val value = A2uiProperty.dynamicNumber(
        "value",
        required = true,
        description = "Bound to /set/NAME, sent first in updateDataModel; any text or value then reads {set.NAME}",
    )
}

/** An amount the person can try others of: what reads it on the panel follows it, on the phone alone. */
internal object SliderPart : Part(
    name = "Slider",
    description = "An amount the person can try others of, from 0. Whatever reads it follows it as it moves, with no " +
        "further question. Only for a question that tries an amount, once a panel, over the chart it moves.",
    properties = listOf(SliderProps.label, SliderProps.most, SliderProps.value),
) {
    @Composable
    override fun A2uiComponentScope.Drawn(properties: A2uiComponentProperties, modifier: Modifier) {
        val scene = LocalSceneWords.current
        val value = properties.bind(SliderProps.value)?.toDouble() ?: return
        val set = properties.bindUpdater(SliderProps.value)
        val top = scene.amount(properties[SliderProps.most]) ?: return
        val step = Steps.first { maxOf(top, value) / it <= MostStops }
        // Never past what there is: a cut of 330 from 321.55 would leave less than nothing.
        val most = maxOf(floor(top / step), ceil(value / step), 1.0) * step
        val type = MaterialTheme.typography
        val ink = MaterialTheme.colorScheme.onSurface
        val written = savedAmount(value, scene.currency).written
        val label = scene.words(properties[SliderProps.label]).orEmpty()
        Column(modifier) {
            EndsLine(
                modifier = Modifier.padding(horizontal = 8.dp),
                start = { Text(label, style = type.bodyMedium.copy(color = ink, fontWeight = FontWeight.Bold)) },
                end = { Text(written, style = type.bodyMedium.copy(color = ink, fontWeight = FontWeight.Bold)) },
            )
            NivySlider(
                modifier = Modifier.padding(horizontal = 8.dp),
                name = label,
                state = written,
                position = value.toFloat(),
                range = 0f..most.toFloat(),
                least = "0",
                most = "%,d".format(Locale.ENGLISH, most.roundToInt()),
                onPosition = { set?.invoke((it / step).roundToInt() * step) },
                track = MaterialTheme.colorScheme.surface,
            )
        }
    }

    // A stop every so much, so that there are 60 at most.
    private val Steps = listOf(1.0, 5.0, 10.0, 25.0, 50.0, 100.0, 250.0, 500.0, 1_000.0, 5_000.0, 10_000.0, 1e6)
    private const val MostStops = 60
}

private val SquaresHeight = 96.dp
private const val Hundred = 100
private const val Across = 20
private const val Down = 5
