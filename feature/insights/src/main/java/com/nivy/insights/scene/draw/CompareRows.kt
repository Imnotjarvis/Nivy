package com.nivy.insights.scene.draw

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Nivy
import com.nivy.domain.usecase.insights.cents
import com.nivy.insights.scene.ScenePart.Compare
import com.nivy.insights.shownAmount
import com.nivy.ui.R
import com.nivy.wallet.ui.component.EndsLine
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendMark
import com.nivy.wallet.ui.component.outlined
import com.nivy.wallet.ui.component.roundBar

/**
 * How several amounts moved between two times, a row each, all on one scale: what each was, in grey, with what
 * was added to it after it, filled, or what was taken off it, outlined, and by how much it moved.
 */
@Composable
internal fun CompareRows(compare: Compare, currency: String) {
    val rows = compare.rows
    val most = remember(rows) { rows.maxOf { maxOf(it.was, it.now) } }
    Column {
        FlowRow(
            modifier = Modifier.padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LegendDot(wasColor(), compare.before)
            val (more, less) = rows.filter { it.moved != 0.0 }.partition { it.moved > 0 }
            if (more.isNotEmpty()) LegendDot(more.color(), stringResource(R.string.insights_more_in, compare.after))
            if (less.isNotEmpty()) {
                val label = stringResource(R.string.insights_less_in, compare.after)
                LegendDot(less.color(), label, mark = LegendMark.Outlined)
            }
        }
        rows.forEach { row ->
            Spacer(Modifier.height(16.dp))
            CompareRow(row, compare, most, currency)
        }
    }
}

// How far a row moved, to the cent.
private val Compare.Row.moved: Double get() = cents(now) - cents(was)

// The legend's color of the rows that moved one way: the accent when the one picked out is the only one.
@Composable
@ReadOnlyComposable
private fun List<Compare.Row>.color(): Color = if (all { it.picked }) Nivy else MaterialTheme.colorScheme.onSurface

// What an amount was: light, for what changed to stand out from it, and still clear on the panel.
@Composable
@ReadOnlyComposable
private fun wasColor(): Color = with(MaterialTheme.colorScheme) { lerp(onSurface, surfaceVariant, WasTone) }

@Composable
private fun CompareRow(row: Compare.Row, compare: Compare, most: Double, currency: String) {
    val moved = row.moved
    val was = wasColor()
    val change = if (moved == 0.0) stringResource(R.string.insights_the_same) else shownChange(moved, currency)
    val color = if (row.picked) Nivy else MaterialTheme.colorScheme.onSurface
    val said = stringResource(
        R.string.insights_was_and_is,
        compare.before,
        shownAmount(row.was, currency),
        compare.after,
        shownAmount(row.now, currency),
    )
    Column(
        Modifier
            .padding(horizontal = 8.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        EndsLine(
            start = { RowName(row.label, picked = row.picked) },
            end = { RowAmount(change) },
        )
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(12.dp)
                .semantics { contentDescription = said },
        ) {
            drawMoved(row, (size.width / most).toFloat(), was, color)
        }
    }
}

// What stayed of the row's amount, in the color of what it [was], then what it moved by, filled or outlined, with
// a gap between the two. A pixel stands for as much on every row, by [scale].
private fun DrawScope.drawMoved(row: Compare.Row, scale: Float, was: Color, change: Color) {
    val stayed = minOf(row.was, row.now).toFloat() * scale
    val radius = 3.dp.toPx()
    fun bar(from: Float, width: Float) = roundBar(Offset(from, 0f), Size(width, size.height), radius)
    if (row.moved == 0.0) {
        drawPath(bar(0f, stayed), was)
        return
    }
    // However little it moved, it's still seen.
    val moved = maxOf(maxOf(row.was, row.now).toFloat() * scale - stayed, 4.dp.toPx())
    val from = minOf(stayed, size.width - moved)
    val before = from - 2.dp.toPx()
    if (before > 0f) drawPath(bar(0f, before), was)
    if (row.moved > 0) drawPath(bar(from, moved), change) else outlined(bar(from, moved), change)
}

// How far what was is from the text's color to the panel's.
private const val WasTone = 0.54f
