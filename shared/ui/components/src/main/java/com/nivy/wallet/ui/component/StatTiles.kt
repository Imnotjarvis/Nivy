package com.nivy.wallet.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy

// The figures a page sums up in tiles, two a row, under a chart: as Budgets, the Balance page's
// month, Trends and the simulator have them.

/**
 * A stat's small grey [label], its [value], in [valueColor] when given, as red for what's over, the
 * text's color otherwise, a [note] under it and, when given, its [trend].
 */
@Immutable
data class Stat(
    val label: String,
    val value: String,
    val note: String,
    val trend: List<Double>? = null,
    val valueColor: Color? = null,
)

/**
 * [stats] as tiles, two a row and as tall as each other, 16 dp from the screen's edges. An odd last
 * tile keeps its width. With [fillsRows], no tile leaves a hole beside it or breaks a word: an odd
 * last tile takes the whole row, and two that can't keep all their words whole side by side go one
 * above the other, each the whole row.
 */
@Composable
fun StatTiles(stats: List<Stat>, modifier: Modifier = Modifier, fillsRows: Boolean = false) {
    Column(modifier = modifier.padding(horizontal = 16.dp)) {
        stats.chunked(2).forEachIndexed { row, pair ->
            if (row > 0) Spacer(Modifier.height(TileGap))
            if (fillsRows) {
                FilledTilesRow(pair)
            } else {
                Row(Modifier.height(IntrinsicSize.Min)) {
                    pair.forEachIndexed { index, stat ->
                        if (index > 0) Spacer(Modifier.width(TileGap))
                        StatTile(stat, Modifier.weight(1f), beside = pair.getOrNull(1 - index))
                    }
                    // An odd last tile keeps its width.
                    if (pair.size == 1) {
                        Spacer(Modifier.width(TileGap))
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

// A row of [tiles] that it fills: two side by side, as tall as each other, where each word of both
// fits in half the row; otherwise each the whole row, one above the other, as a tile alone is.
@Composable
private fun FilledTilesRow(tiles: List<Stat>) {
    Layout(
        content = { tiles.forEachIndexed { index, stat -> StatTile(stat, beside = tiles.getOrNull(1 - index)) } },
    ) { measurables, constraints ->
        val gap = TileGap.roundToPx()
        val width = constraints.maxWidth
        val half = (width - gap) / 2
        val sideBySide = measurables.size == 2 &&
            measurables.all { it.minIntrinsicWidth(Constraints.Infinity) <= half }
        if (sideBySide) {
            val height = measurables.maxOf { it.minIntrinsicHeight(half) }
            val placeables = measurables.map { it.measure(Constraints.fixed(half, height)) }
            layout(width, height) {
                placeables.first().place(0, 0)
                placeables.last().place(width - half, 0)
            }
        } else {
            val placeables = measurables.map { it.measure(Constraints.fixed(width, it.minIntrinsicHeight(width))) }
            layout(width, placeables.sumOf { it.height } + gap * placeables.lastIndex) {
                var y = 0
                placeables.forEach {
                    it.place(0, y)
                    y += it.height + gap
                }
            }
        }
    }
}

// A tile: its label, in regular weight so the value leads, over the value and the note, 4 dp apart,
// and the trend's line 8 dp under them, at the tile's foot. The label is whole, on as many lines as it
// needs, and as many as the one [beside] it, so that their values are level. Nothing is cut silently: the
// value and the note take up to two lines, and an ellipsis ends what still doesn't fit.
@Composable
private fun StatTile(stat: Stat, modifier: Modifier = Modifier, beside: Stat? = null) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        val label = MaterialTheme.typography.labelMedium.copy(color = Gray, fontWeight = FontWeight.Normal)
        Box {
            // The label beside it, unseen: only its lines count.
            if (beside != null) Text(beside.label, Modifier.alpha(0f).clearAndSetSemantics {}, style = label)
            Text(text = stat.label, style = label)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = stat.value,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium.copy(
                color = stat.valueColor ?: MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold,
            ),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stat.note,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall.copy(color = Gray),
        )
        val trend = stat.trend
        if (trend != null && trend.size > 1) {
            // Level with the line of the tile beside it.
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(8.dp))
            Sparkline(trend, Nivy)
        }
    }
}

/** A small line of [values], its last one marked, scaled from their lowest to their highest. */
@Composable
private fun Sparkline(values: List<Double>, color: Color, modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
    ) {
        val min = values.min()
        val span = (values.max() - min).takeIf { it > 0 } ?: 1.0
        val step = size.width / (values.size - 1)
        fun y(value: Double) = size.height - ((value - min) / span).toFloat() * size.height
        val line = Path().apply {
            values.forEachIndexed { index, value ->
                if (index == 0) moveTo(0f, y(value)) else lineTo(index * step, y(value))
            }
        }
        drawPath(line, color, style = Stroke(SparkWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color, SparkPoint.toPx(), Offset(size.width, y(values.last())))
    }
}

private val SparkWidth = 2.dp
private val SparkPoint = 3.dp

// Between tiles, across a row and down to the next.
private val TileGap = 12.dp
