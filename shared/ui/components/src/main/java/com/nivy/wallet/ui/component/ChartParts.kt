package com.nivy.wallet.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.IconSize
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.utils.formatDecimals
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

// The small pieces the stats screens draw their panels with: axis labels, bars, shares, rows and
// tiles. Inside a [ChartPanel], rows sit 8 dp in, under its title.

/**
 * The title of a group of panels: 24 dp in, as the page's text is, and 32 dp under what's above it,
 * or [top] where a line above leads it.
 */
@Composable
fun GroupTitle(text: String, modifier: Modifier = Modifier, top: Dp = 32.dp) {
    Text(
        modifier = modifier.padding(start = 24.dp, top = top, end = 24.dp, bottom = 12.dp),
        text = text,
        style = MaterialTheme.typography.titleLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold,
        ),
    )
}

/** A panel's legend in words, where there's no color to tell apart: a range, an average. */
@Composable
fun LegendText(text: String, modifier: Modifier = Modifier) {
    Text(modifier = modifier, text = text, style = MaterialTheme.typography.labelMedium.copy(color = Gray))
}

/**
 * Labels under a chart, each centered on its place across it, from 0 to 1, and kept inside it. The
 * [optional] ones, by index, are left out where they'd come nearer than 8 dp to a label that stays:
 * as a chart's end beside its "Today". The marked one, [selectedIndex], always stays.
 */
@Composable
fun AxisLabels(
    labels: List<Pair<Float, String>>,
    modifier: Modifier = Modifier,
    selectedIndex: Int? = null,
    optional: Set<Int> = emptySet(),
) {
    val mayGo = optional - setOfNotNull(selectedIndex)
    Layout(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        content = {
            labels.forEachIndexed { index, (_, text) ->
                Text(
                    text = text,
                    maxLines = 1,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (index == selectedIndex) MaterialTheme.colorScheme.onSurface else Gray,
                        fontWeight = if (index == selectedIndex) FontWeight.ExtraBold else FontWeight.Normal,
                    ),
                )
            }
        },
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints()) }
        val width = constraints.maxWidth
        val lefts = placeables.mapIndexed { index, placeable ->
            (labels[index].first * width - placeable.width / 2f).roundToInt()
                .coerceIn(0, (width - placeable.width).coerceAtLeast(0))
        }
        val spans = placeables.mapIndexed { index, placeable -> lefts[index]..lefts[index] + placeable.width }
        val gap = LabelsGap.roundToPx()
        layout(width, placeables.maxOfOrNull { it.height } ?: 0) {
            placeables.forEachIndexed { index, placeable ->
                if (!leftOut(index, spans, mayGo, gap)) placeable.place(lefts[index], 0)
            }
        }
    }
}

/**
 * Whether the label at [index], one of the [optional], is left out: it would come nearer than [gap]
 * to a label that stays. [spans] are the labels' edges across the chart, left to right.
 */
internal fun leftOut(index: Int, spans: List<IntRange>, optional: Set<Int>, gap: Int): Boolean =
    index in optional && spans.indices.any { other ->
        other !in optional &&
            spans[index].first < spans[other].last + gap &&
            spans[other].first < spans[index].last + gap
    }

/** [labels] centered on equal slots across a chart, as its bars are. */
fun evenly(labels: List<String>): List<Pair<Float, String>> =
    labels.mapIndexed { index, label -> (index + SlotMiddle) / labels.size to label }

/** What a label under the bars shows of its point: the day's number, its date, the month's name, the year. */
enum class BarLabel { DayNumber, Date, MonthName, Year }

/** What a bar's [label] says of its [point]: "14", "Nov 14", "Nov" or "2026". */
@Composable
@ReadOnlyComposable
fun barLabelText(point: LocalDate, label: BarLabel): String = when (label) {
    BarLabel.DayNumber -> "${point.dayOfMonth}"
    BarLabel.Date -> dayLabel(point)
    BarLabel.MonthName -> pointLabel(point, ChartStep.Month, spansYears = false)
    BarLabel.Year -> "${point.year}"
}

/**
 * The labels under a bar for each of the [points], each its point's index and what it shows, so
 * that they never meet: a calendar month's days a week apart and its last; other days, the first
 * and the last, and each 1st of a month clear of both; up to a year of months, at most six names;
 * more, the year at each January; years, at most six.
 */
fun barLabels(points: List<LocalDate>, step: ChartStep): List<Pair<Int, BarLabel>> {
    if (points.isEmpty()) return emptyList()
    val last = points.lastIndex
    fun every(label: BarLabel) = (0..last step ceil(points.size / MaxLabels.toDouble()).toInt()).map { it to label }
    return when {
        step == ChartStep.Day && points.first().dayOfMonth == 1 && points.first().month == points.last().month ->
            ((0..last step DaysInWeek).filter { last - it >= DaysInWeek / 2 } + last).map { it to BarLabel.DayNumber }

        step == ChartStep.Day -> {
            val firsts = (1 until last).filter { index ->
                val at = (index + SlotMiddle) / points.size
                points[index].dayOfMonth == 1 && at > DateEdgeRoom && at < 1 - DateEdgeRoom
            }
            (listOf(0) + firsts + last).distinct().map { it to BarLabel.Date }
        }

        step == ChartStep.Month && points.size <= MonthsInYear -> every(BarLabel.MonthName)
        step == ChartStep.Month -> points.indices.filter { points[it].monthValue == 1 }.map { it to BarLabel.Year }
        else -> every(BarLabel.Year)
    }
}

/**
 * A bar for each of [values] over its label; [notes], when given, under the labels. The
 * [highlight]ed slot stands out on the panel, as a chosen month does on Trends. Each bar is drawn as
 * its [looks] has it, filled without one. The [optionalLabels], by index, give way where they'd come
 * near a label that stays, as [AxisLabels]' optional ones do; the highlighted one always stays.
 */
@Composable
fun LabeledBars(
    values: List<Double>,
    labels: List<String>,
    color: Color,
    modifier: Modifier = Modifier,
    highlight: Int? = null,
    notes: List<String>? = null,
    height: Dp = 96.dp,
    looks: List<BarLook>? = null,
    optionalLabels: Set<Int> = emptySet(),
) {
    val slotColor = MaterialTheme.colorScheme.surface
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val slot = size.width / values.size
        val bar = slot * BarFraction
        val max = values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
        if (highlight != null) pickedSlot(highlight, values.size, slotColor)
        values.forEachIndexed { index, value ->
            val barHeight = ((value / max).toFloat() * (size.height - BarTopSpace.toPx()))
                .coerceAtLeast(MinBarHeight.toPx())
            val topLeft = Offset(index * slot + (slot - bar) / 2, size.height - barHeight)
            val radius = minOf(bar / 2, BarRadius.toPx())
            val look = looks?.getOrNull(index) ?: BarLook.Whole
            val fill = if (look == BarLook.Whole && value == 0.0) color.copy(alpha = EmptyAlpha) else color
            lookBar(look, fill, topLeft, Size(bar, barHeight), radius)
        }
    }
    AxisLabels(evenly(labels), selectedIndex = highlight, optional = optionalLabels)
    if (notes != null) AxisLabels(evenly(notes))
}

/** A row of [ShareRows]: its [label] over a [note], and its [share] of the whole, from 0 to 1. */
@Immutable
data class ShareRow(val label: String, val note: String, val share: Double)

/**
 * Each row's label, a bar of its share, the largest full, and the share in percent: the rows'
 * shares rounded together ([tenthsOfWhole]), so those of a whole come to 100.0%. The labels and
 * their notes take the width of the widest of them, and 12 dp more, 108 dp at least, so that the
 * bars start level, but no more than half the row: a label or note wider than that goes on onto
 * more lines, never cut. The shares take the width of the widest of them, and 8 dp more, 60 dp at
 * least, so large text never cuts one either.
 */
@Composable
fun ShareRows(rows: List<ShareRow>, color: Color, modifier: Modifier = Modifier, highlight: Int? = null) {
    val track = MaterialTheme.colorScheme.surface
    val max = rows.maxOfOrNull { it.share }?.takeIf { it > 0 } ?: 1.0
    val tenths = tenthsOfWhole(rows.map { it.share })
    val label = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface)
    val labelStyles = rows.indices.map { index ->
        label.copy(fontWeight = if (index == highlight) FontWeight.ExtraBold else FontWeight.Bold)
    }
    val noteStyle = MaterialTheme.typography.labelSmall.copy(color = Gray)
    val measurer = rememberTextMeasurer()
    val widest = rows.mapIndexed { index, row ->
        maxOf(
            measurer.measure(row.label, labelStyles[index]).size.width,
            measurer.measure(row.note, noteStyle).size.width,
        )
    }.maxOrNull() ?: 0
    val labelsWidth = maxOf(with(LocalDensity.current) { widest.toDp() } + ShareLabelGap, MinLabelsWidth)
    val percentStyle = MaterialTheme.typography.bodyMedium.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Bold,
    )
    val widestPercent = tenths.maxOfOrNull { measurer.measure(percentTenths(it), percentStyle).size.width } ?: 0
    val percentWidth = maxOf(with(LocalDensity.current) { widestPercent.toDp() } + PercentGap, PercentWidth)
    Column(modifier) {
        rows.forEachIndexed { index, row ->
            if (index > 0) Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.widthUpToHalf(labelsWidth)) {
                    Text(text = row.label, style = labelStyles[index])
                    Text(text = row.note, style = noteStyle)
                }
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(12.dp)
                ) {
                    drawRoundRect(track, size = size, cornerRadius = CornerRadius(size.height / 2))
                    drawRoundRect(
                        color,
                        size = Size((row.share / max).toFloat() * size.width, size.height),
                        cornerRadius = CornerRadius(size.height / 2),
                    )
                }
                Text(
                    modifier = Modifier.width(percentWidth),
                    text = percentTenths(tenths[index]),
                    maxLines = 1,
                    textAlign = TextAlign.End,
                    style = percentStyle,
                )
            }
        }
    }
}

// [width], but no more than half the room there is, what's in it going on onto more lines.
private fun Modifier.widthUpToHalf(width: Dp): Modifier = layout { measurable, constraints ->
    val side = minOf(width.roundToPx(), constraints.maxWidth / 2)
    val placeable = measurable.measure(constraints.copy(minWidth = side, maxWidth = side))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** One bar split into [parts], each its amount's share of the bar, in its color. */
@Composable
fun SplitBar(parts: List<Pair<Double, Color>>, modifier: Modifier = Modifier) {
    val gap = MaterialTheme.colorScheme.surfaceVariant
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(16.dp)
    ) {
        val total = parts.sumOf { it.first }.takeIf { it > 0 } ?: return@Canvas
        var left = 0f
        parts.forEach { (amount, color) ->
            val width = (amount / total).toFloat() * size.width
            drawRoundRect(
                color,
                topLeft = Offset(left, 0f),
                size = Size(width, size.height),
                cornerRadius = CornerRadius(size.height / 2),
            )
            left += width
            // The panel's color between parts, so that each reads on its own.
            drawLine(gap, Offset(left, 0f), Offset(left, size.height), strokeWidth = PartGap.toPx())
        }
    }
}

/**
 * A track filled to [fraction], from 0 to 1, and light-filled on to [likely] when there's one
 * ([lightFilled]), as what's likely isn't final yet.
 */
@Composable
fun ProgressBar(fraction: Double, color: Color, modifier: Modifier = Modifier, likely: Double? = null) {
    val track = MaterialTheme.colorScheme.surface
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(12.dp)
    ) {
        val radius = CornerRadius(size.height / 2)
        fun width(share: Double) = share.coerceIn(0.0, 1.0).toFloat() * size.width
        drawRoundRect(track, size = size, cornerRadius = radius)
        if (likely != null && width(likely) > 0f) {
            lightFilled(roundBar(Offset.Zero, Size(width(likely), size.height), size.height / 2), color)
        }
        drawRoundRect(color, size = Size(width(fraction), size.height), cornerRadius = radius)
    }
}

/**
 * A row of a list in a panel: a [dot] of color, or a tick in its place where the row is [ticked], as
 * a chosen one is, or a short [lead], a [title], in [titleColor], over a [note] of
 * up to two lines, or [noteLines] where that's more, a [value], and a [trailing] share or change. A
 * note too long ends in an ellipsis, and so does a title, unless it's a name that [wrapsTitle]: that
 * goes on onto more lines, as a name is never cut. With a note of several lines, or a note or a
 * title that wraps, the row lines up at its top. A row that opens what's behind its amount, [onOpen],
 * has the amount underlined and answers all across it, 48 dp tall at least.
 */
@Composable
fun InfoRow(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    noteLines: Int = 1,
    lead: String? = null,
    dot: Color? = null,
    ticked: Boolean = false,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    trailing: String? = null,
    trailingColor: Color = Gray,
    wrapsTitle: Boolean = false,
    onOpen: (() -> Unit)? = null,
) {
    // Whether the note, or the title, took a second line: set as it's laid out, and read only as the
    // row places what it holds, after it, so that the row lines up at its top on the very frame the
    // text wraps in.
    val wraps = remember { mutableStateOf(false) }
    val titleWraps = remember { mutableStateOf(false) }
    val hasNote = note != null
    val fromTop = remember(noteLines, hasNote, wrapsTitle) {
        {
            noteLines > 1 || (hasNote && wraps.value) || (wrapsTitle && titleWraps.value)
        }
    }
    val alignment = remember(fromTop) {
        Alignment.Vertical { size, space ->
            (if (fromTop()) Alignment.Top else Alignment.CenterVertically).align(size, space)
        }
    }
    val opens = if (onOpen == null) {
        Modifier
    } else {
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = 48.dp)
            .padding(vertical = OpeningRowInset)
            .wrapContentHeight()
    }
    Row(
        modifier = modifier
            .then(opens)
            .padding(horizontal = 8.dp),
        verticalAlignment = alignment,
    ) {
        if (dot != null || ticked) {
            val fill = dot?.takeUnless { ticked } ?: Color.Transparent
            Box(
                modifier = Modifier
                    // Beside the title's line, when the row lines up at its top.
                    .offset { IntOffset(0, if (fromTop()) 6.dp.roundToPx() else 0) }
                    .size(10.dp)
                    .background(fill, MaterialTheme.shapes.extraSmall),
                contentAlignment = Alignment.Center,
            ) {
                // Its mark where the dot would be, about as wide.
                if (ticked) NivyIcon(R.drawable.ic_check, size = IconSize.Small, tint = titleColor)
            }
            Spacer(Modifier.width(8.dp))
        }
        if (lead != null) {
            Text(
                modifier = Modifier.width(56.dp),
                text = lead,
                maxLines = 1,
                style = MaterialTheme.typography.labelMedium.copy(color = Gray),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                maxLines = if (wrapsTitle) Int.MAX_VALUE else 1,
                overflow = if (wrapsTitle) TextOverflow.Clip else TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium.copy(color = titleColor, fontWeight = FontWeight.Bold),
                onTextLayout = { titleWraps.value = it.lineCount > 1 },
            )
            if (note != null) {
                Text(
                    text = note,
                    maxLines = maxOf(noteLines, 2),
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall.copy(color = Gray),
                    onTextLayout = { wraps.value = it.lineCount > 1 },
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            maxLines = 1,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = valueColor,
                textDecoration = if (onOpen != null) TextDecoration.Underline else null,
            ),
        )
        if (trailing != null) {
            Text(
                modifier = Modifier.widthIn(min = 60.dp),
                text = trailing,
                maxLines = 1,
                textAlign = TextAlign.End,
                style = MaterialTheme.typography.bodyMedium.copy(color = trailingColor, fontWeight = FontWeight.Bold),
            )
        }
    }
}

/** [items], each as [row] draws it, one under the other. */
@Composable
fun <T> InfoRows(items: List<T>, modifier: Modifier = Modifier, row: @Composable (T) -> Unit) {
    Column(modifier) {
        items.forEachIndexed { index, item ->
            if (index > 0) Spacer(Modifier.height(12.dp))
            row(item)
        }
    }
}

/**
 * An amount in a panel's words, bold and in its own [color], that opens the transactions behind it,
 * [onOpen]: underlined, as a link is. Compose stretches its reach to 48 dp, nothing else to tap being
 * that close. Without anything to open, it's the words alone. Its text is 4 dp in from its sides, so
 * that the tap's round corners don't cut the line: 4 dp from a panel's content edge, it lines up with
 * the panel's notes.
 */
@Composable
fun AmountLink(
    text: String,
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    Text(
        modifier = modifier
            .then(
                if (onOpen == null) {
                    Modifier
                } else {
                    Modifier
                        .clip(MaterialTheme.shapes.small)
                        .clickable(role = Role.Button, onClick = onOpen)
                }
            )
            .padding(horizontal = 4.dp),
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(
            color = color,
            fontWeight = FontWeight.Bold,
            textDecoration = if (onOpen != null) TextDecoration.Underline else null,
        ),
    )
}

/**
 * A short note under a chart, in a panel: its finding, bold, or in [FontWeight.Normal] a fact under
 * the finding, in the text's color or green or red.
 */
@Composable
fun PanelNote(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    fontWeight: FontWeight = FontWeight.Bold,
) {
    Text(
        modifier = modifier.padding(horizontal = 8.dp),
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(color = color, fontWeight = fontWeight),
    )
}

/**
 * A small grey line of context under a panel's note, 8 dp in as the note is: a date, a count, a
 * source, a range, or how to use the chart. One fact a line; each note decides what may go grey.
 */
@Composable
fun ContextNote(text: String, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier.padding(horizontal = 8.dp),
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(color = Gray),
    )
}

/** A share, from 0 to 1, in whole percent. */
fun percent(share: Double): String = "${(share * Hundred).roundToInt()}%"

/**
 * [shares] of a whole, each from 0 to 1, in tenths of a percent that add up to what the shares add
 * up to, a thousand for a whole: each rounded down, then a tenth more to those that lost the most
 * by it, the first of two that lost as much. So each is within a tenth of its share, and a list of
 * them, written with [percentTenths], comes to 100.0%, which shares each rounded on its own often
 * miss. A share below zero, as what went over, is counted as it is.
 */
fun tenthsOfWhole(shares: List<Double>): List<Int> {
    val exact = shares.map { it * Thousand }
    val tenths = exact.map { floor(it).toInt() }.toMutableList()
    val left = exact.sum().roundToInt() - tenths.sum()
    exact.indices.sortedByDescending { exact[it] - floor(exact[it]) }.take(left).forEach { tenths[it]++ }
    return tenths
}

/** Tenths of a percent as a percentage, to its tenth: 333 is 33.3%, 200 is 20.0%. */
fun percentTenths(tenths: Int): String = "${(tenths / Ten).formatDecimals(1)}%"

private const val SlotMiddle = 0.5f
private const val Hundred = 100
private const val Thousand = 1000
private const val Ten = 10.0
private const val MaxLabels = 6
private const val MonthsInYear = 12
private const val DaysInWeek = 7

// A date between the first and the last, kept inside the chart, meets neither nearer than this.
private const val DateEdgeRoom = 0.25f
private const val BarFraction = 0.5f

// An optional label under a chart gives way where it would come nearer than this to one that stays.
private val LabelsGap = 8.dp
private const val EmptyAlpha = 0.25f

// The least a share row's label and note take, so that short ones still line the bars up, and the
// least room between the widest of them and the bars.
private val MinLabelsWidth = 108.dp
private val ShareLabelGap = 12.dp

// The least a share row's percent takes, and the least room between the widest of them and the bars.
private val PercentWidth = 60.dp
private val PercentGap = 8.dp

// A row that opens has this over and under its text, for the tap's fill; a short one has more.
private val OpeningRowInset = 6.dp
private val BarRadius = 6.dp
private val BarTopSpace = 10.dp
private val MinBarHeight = 2.dp
private val PartGap = 3.dp
