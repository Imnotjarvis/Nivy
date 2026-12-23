package com.nivy.wallet.ui.edit.core

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp

/**
 * A row's [name] and what's at its [end], each one element or none, with a [note] under the name: side by
 * side, [gap] apart at least, both in the middle of the row. Nothing is cut: where the end doesn't fit
 * beside the name, it goes under it, at the name's edge, and the note after it.
 *
 * The name keeps to one line beside it, unless it [wrapsName], giving way to the end as far as its
 * longest word lets it. The note takes two lines there at most.
 */
@Composable
internal fun NameAndEnd(
    name: @Composable () -> Unit,
    end: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    gap: Dp = 16.dp,
    wrapsName: Boolean = false,
    note: @Composable () -> Unit = {},
) {
    Layout(contents = listOf(name, end, note), modifier = modifier) { (names, ends, notes), constraints ->
        val width = constraints.maxWidth
        val left = width - ends.sumOf { it.maxIntrinsicWidth(Constraints.Infinity) + gap.roundToPx() }
        val beside = names.all { it.leastWidth(wrapsName) <= left } && notes.all { it.fitsTwoLines(left) }

        val whole = Constraints(maxWidth = width)
        val text = if (beside) Constraints(maxWidth = left) else whole
        val (named, noted) = listOf(names, notes).map { texts -> texts.map { it.measure(text) } }
        val ended = ends.map { it.measure(whole) }

        // A line of text keeps 12 dp from the row's edges, and what's taller, as a chip, 8 dp.
        val texts = (named + noted).sumOf { it.height }
        val endHeight = ended.sumOf { it.height }
        val under = if (beside || ended.isEmpty()) 0 else endHeight + UnderName.roundToPx()
        val height = constraints.constrainHeight(
            maxOf(texts + under + TextEdge.roundToPx() * 2, endHeight + EndEdge.roundToPx() * 2)
        )
        layout(width, height) {
            var y = (height - texts - under) / 2
            named.forEach {
                it.placeRelative(0, y)
                y += it.height
            }
            ended.forEach {
                if (beside) {
                    it.placeRelative(width - it.width, (height - it.height) / 2)
                } else {
                    it.placeRelative(0, y + UnderName.roundToPx())
                    y += under
                }
            }
            noted.forEach { it.placeRelative(0, y) }
        }
    }
}

// On one line, or, wrapping, its longest word.
private fun IntrinsicMeasurable.leastWidth(wraps: Boolean): Int =
    if (wraps) minIntrinsicWidth(Constraints.Infinity) else maxIntrinsicWidth(Constraints.Infinity)

private fun IntrinsicMeasurable.fitsTwoLines(width: Int): Boolean =
    minIntrinsicWidth(Constraints.Infinity) <= width &&
        minIntrinsicHeight(width) <= minIntrinsicHeight(Constraints.Infinity) * 2

private val TextEdge = 12.dp
private val EndEdge = 8.dp
private val UnderName = 4.dp
