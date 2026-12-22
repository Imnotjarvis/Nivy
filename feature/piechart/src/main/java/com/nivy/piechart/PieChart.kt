package com.nivy.piechart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.asMark
import com.nivy.design.system.colors.toComposeColor
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

// Angles in degrees; slices start at the top, a quarter turn before 0 (3 o'clock).
private const val FullTurn = 360.0
private const val QuarterTurn = 90.0

// The donut's outer edge, and the hole's: inside it the page shows.
private val Radius = 112.dp
private val HoleRadius = 50.dp

// In minimal colors, the gap between slices.
private val GapWidth = 3.dp

// How much of its color a slice keeps while another one is picked.
private const val FadedAlpha = 0.15f

/** A slice of the chart: what it stands for, a category or an account, in its color, for its amount. */
@Immutable
data class PieSlice<T>(
    val item: T,
    val color: Color,
    val amount: Double,
)

/**
 * A category's color as its slice and its row's dot draw it, one color for both: in minimal colors
 * its grey as a mark, and grey for Unspecified, the transactions without one.
 */
internal fun categoryColor(category: Category?): Color = category?.color?.value?.toComposeColor()?.asMark() ?: Gray

/** An account's color as its slice and its row's dot draw it, its grey as a mark in minimal colors. */
internal fun accountColor(account: Account): Color = account.color.value.toComposeColor().asMark()

/** Each category's slice, in its color (see [categoryColor]). */
internal fun categorySlices(categoryAmounts: List<CategoryAmount>): ImmutableList<PieSlice<SelectedCategory>> =
    categoryAmounts.map { PieSlice(SelectedCategory(it.category), categoryColor(it.category), it.amount) }
        .toImmutableList()

/** Each account's slice, in its color (see [accountColor]). */
internal fun accountSlices(accountAmounts: List<AccountAmount>): ImmutableList<PieSlice<Account>> =
    accountAmounts.map { PieSlice(it.account, accountColor(it.account), it.amount) }.toImmutableList()

/**
 * A donut of [slices], the largest first from the top, around a hole that shows the page. With one
 * [selected], the others fade; a tap on a slice reports its item, and a tap elsewhere null: items
 * aren't null, so that no slice reads as a tap off the chart.
 */
@Composable
internal fun <T : Any> PieChart(
    slices: ImmutableList<PieSlice<T>>,
    selected: T?,
    onSliceClick: (T?) -> Unit,
) {
    val arcs = remember(slices) { arcs(slices) }
    val onClick by rememberUpdatedState(onSliceClick)
    // In minimal colors slices are greys, two maybe alike: gaps in the page's color set them apart.
    val gapColor = MaterialTheme.colorScheme.background.takeIf { ColorMode.minimal && arcs.size > 1 }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentWidth()
            .size(Radius * 2)
            .pointerInput(arcs) {
                detectTapGestures { tap ->
                    val fromCenter = tap - size.center.toOffset()
                    val onRing = fromCenter.getDistance() in HoleRadius.toPx()..Radius.toPx()
                    onClick(if (onRing) arcs.under(fromCenter)?.item else null)
                }
            },
    ) {
        // Each slice is a stroke as wide as the ring, along the circle halfway between its edges.
        val ring = Radius.toPx() - HoleRadius.toPx()
        arcs.forEach { arc ->
            val start = arc.start - QuarterTurn
            drawArc(
                color = arc.slice.color,
                alpha = if (selected == null || arc.slice.item == selected) 1f else FadedAlpha,
                startAngle = start.toFloat(),
                sweepAngle = arc.sweep.toFloat(),
                useCenter = false,
                topLeft = Offset(ring / 2, ring / 2),
                size = Size(size.width - ring, size.height - ring),
                style = Stroke(ring),
            )
            // A gap across the ring where each slice starts, so it ends where the next starts.
            if (gapColor != null) {
                val angle = Math.toRadians(start)
                val outward = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                drawLine(
                    color = gapColor,
                    start = center + outward * HoleRadius.toPx(),
                    end = center + outward * Radius.toPx(),
                    strokeWidth = GapWidth.toPx(),
                )
            }
        }
    }
}

// A slice's place on the ring, in degrees clockwise from the top.
private class Arc<T>(val slice: PieSlice<T>, val start: Double, val sweep: Double)

private fun <T> arcs(slices: List<PieSlice<T>>): List<Arc<T>> {
    val drawn = slices.filter { it.amount != 0.0 }.sortedByDescending { it.amount }
    val total = drawn.sumOf { it.amount }
    var start = 0.0
    return drawn.map { slice ->
        Arc(slice, start, sweep = FullTurn * slice.amount / total).also { start += it.sweep }
    }
}

// The slice a point is on, by its angle from the ring's center: 0 at 3 o'clock, as atan2 counts it.
private fun <T> List<Arc<T>>.under(point: Offset): PieSlice<T>? {
    val angle = (Math.toDegrees(atan2(point.y, point.x).toDouble()) + QuarterTurn).mod(FullTurn)
    return lastOrNull { it.start <= angle }?.slice
}
