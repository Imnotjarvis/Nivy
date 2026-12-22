package com.nivy.reports.trends

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.wallet.ui.component.ChartPointRing
import com.nivy.wallet.ui.component.chartLine
import com.nivy.wallet.ui.component.heldMarker
import com.nivy.wallet.ui.component.pickedSlot
import com.nivy.wallet.ui.component.selects

/**
 * What the accounts held at each month's end, [owned], stacked up from the bottom in [ownedColors].
 * With something [owed], that is stacked down from a zero line in [owedColors], the net worth's line
 * runs across, and the chosen month, when one is, is marked on it. With an [onSelect], a tap or a
 * drag across chooses one.
 */
@Composable
internal fun StackedArea(
    owned: List<List<Double>>,
    ownedColors: List<Color>,
    owed: List<List<Double>>,
    owedColors: List<Color>,
    selected: Int?,
    onSelect: ((Int) -> Unit)? = null,
) {
    val highlight = MaterialTheme.colorScheme.surface
    val ring = MaterialTheme.colorScheme.surfaceVariant
    val count = (owned.firstOrNull() ?: owed.firstOrNull())?.size ?: 0
    val select = rememberUpdatedState(onSelect)
    val haptics = LocalHapticFeedback.current
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (owed.isEmpty()) AreaHeight else OwedAreaHeight)
            .testTag("trends_accounts_chart")
            .selects(count, select, haptics)
    ) {
        if (count < 2) return@Canvas
        val width = size.width / count
        fun x(index: Int) = index * width + width / 2
        if (owed.isEmpty()) {
            val totals = (0 until count).map { month -> owned.sumOf { it[month] } }
            val max = (totals.maxOrNull() ?: 0.0).takeIf { it > 0 }?.times(Headroom) ?: 1.0
            if (selected != null) pickedSlot(selected, count, highlight)
            bands(owned, ownedColors, count, ::x) { size.height - (it / max).toFloat() * size.height }
            return@Canvas
        }
        val ownedTotals = (0 until count).map { month -> owned.sumOf { it[month] } }
        val owedTotals = (0 until count).map { month -> owed.sumOf { it[month] } }
        val net = ownedTotals.zip(owedTotals) { held, debt -> held - debt }
        val max = maxOf(ownedTotals.max(), net.max()) * Headroom
        val min = minOf(-owedTotals.max(), net.min(), 0.0) * Headroom
        val span = (max - min).takeIf { it > 0 } ?: 1.0
        // Room over the highest point for the ring around it.
        val top = ChartPointRing.toPx()
        fun y(value: Double) = top + ((max - value) / span).toFloat() * (size.height - top)

        if (selected != null) pickedSlot(selected, count, highlight)
        bands(owned, ownedColors, count, ::x) { y(it) }
        bands(owed, owedColors, count, ::x) { y(-it) }
        drawLine(Gray, Offset(0f, y(0.0)), Offset(size.width, y(0.0)), ZeroWidth.toPx())
        val points = net.indices.map { Offset(x(it), y(net[it])) }
        // The panel's color along the line, so it reads over a band of a color near its own.
        chartLine(points, ring, NetWidth + NetEdge * 2)
        chartLine(points, Nivy, NetWidth)
        if (selected != null) heldMarker(points[selected], Nivy, ring, Gray)
    }
}

// Each of [series]' bands, stacked one over the other from nothing, in [colors]: [y] places an amount.
private fun DrawScope.bands(
    series: List<List<Double>>,
    colors: List<Color>,
    count: Int,
    x: (Int) -> Float,
    y: (Double) -> Float,
) {
    var below = List(count) { 0.0 }
    series.forEachIndexed { index, values ->
        val above = below.zip(values) { under, value -> under + value }
        val band = Path().apply {
            moveTo(x(0), y(above[0]))
            for (month in 1 until count) lineTo(x(month), y(above[month]))
            for (month in count - 1 downTo 0) lineTo(x(month), y(below[month]))
            close()
        }
        drawPath(band, colors[index].copy(alpha = BandAlpha))
        below = above
    }
}

private val OwedAreaHeight = 180.dp
private val ZeroWidth = 1.dp
private val NetWidth = 2.dp
private val NetEdge = 1.dp
