package com.nivy.settings

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Settings' icons look about as big as each other: the outline of each one's drawing, its convex
 * hull, covers about as much as the others' do, as Material's icon keylines give a circle, a
 * square and a long shape about the same area. Measured on the whole screen as it's drawn, with
 * each of the theme row's icons, and with the lock's delay row showing.
 */
@OptIn(ExperimentalFoundationApi::class)
@RunWith(TestParameterInjector::class)
class SettingsIconsLayoutTest(
    @TestParameter
    private val theme: Theme,
) {
    private var frame: BufferedImage? = null

    @get:Rule
    val paparazzi = measuringPaparazzi(screenHeight = ScreenHeight) { frame = it }

    @Test
    fun `settings' icons look about as big as each other`() {
        // when
        paparazzi.snapshot {
            NivyPreview(theme = if (theme == Theme.AUTO) Theme.LIGHT else theme) {
                CompositionLocalProvider(LocalContext provides ActivityStandIn(LocalContext.current)) {
                    UI(currencyCode = "EUR", theme = theme, onSwitchTheme = {}, lockApp = true, onSetCurrency = {})
                }
            }
        }

        // then
        val sizes = frame!!.iconSizes()
        assertEquals("rows", Rows, sizes.size)
        val median = sizes.map { it.second }.sorted()[sizes.size / 2]
        val off = sizes.filter { (_, size) -> abs(size / median - 1) > Tolerance }
        assertEquals(
            "icons more than ${(Tolerance * 100).toInt()}% off the median, ${"%.1f".format(median)} dp",
            "",
            off.joinToString { (row, size) -> "row $row: ${"%.1f".format(size)} dp" },
        )
    }
}

// Each row's icon, top to bottom, and its size: the side of a square as big as its outline, in
// dp. A row is a block of the screen; its icon, the first drawing from its start, columns of ink
// with gaps narrower than the gaps before its text.
private fun BufferedImage.iconSizes(): List<Pair<Int, Double>> {
    val page = getRGB(1, height / 3)
    val inBlocks = px(BlockMargin) + 4
    val rows = (0 until height).filter { y -> distance(getRGB(inBlocks, y), page) > Page }
    val blocks = rows.fold(mutableListOf<IntRange>()) { blocks, y ->
        val last = blocks.lastOrNull()
        if (last != null && last.last == y - 1) blocks[blocks.lastIndex] = last.first..y else blocks += y..y
        blocks
    }.filter { it.last - it.first >= px(RowMinHeight) }
    return blocks.mapIndexed { index, block -> index + 1 to iconSize(block, getRGB(inBlocks + 2, block.center())) }
}

private fun BufferedImage.iconSize(block: IntRange, background: Int): Double {
    val ys = block.first + Inset..block.last - Inset
    val columns = mutableListOf<Triple<Int, Int, Int>>()
    var x = px(BlockMargin) + Inset
    var gap = 0
    while (gap < px(IconGap) && x < width) {
        val ink = ys.filter { y -> distance(getRGB(x, y), background) > Ink }
        if (ink.isNotEmpty()) {
            columns += Triple(x, ink.first(), ink.last() + 1)
            gap = 0
        } else if (columns.isNotEmpty()) {
            gap++
        }
        x++
    }
    val corners = columns.flatMap { (x, top, bottom) ->
        listOf(x to top, x to bottom, x + 1 to top, x + 1 to bottom)
    }
    return sqrt(area(hull(corners))) / PxPerDp
}

// Andrew's monotone chain: the outline around the points, counterclockwise.
private fun hull(points: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
    val sorted = points.distinct().sortedWith(compareBy({ it.first }, { it.second }))
    fun cross(o: Pair<Int, Int>, a: Pair<Int, Int>, b: Pair<Int, Int>) =
        (a.first - o.first).toLong() * (b.second - o.second) - (a.second - o.second).toLong() * (b.first - o.first)
    fun half(points: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
        val chain = mutableListOf<Pair<Int, Int>>()
        points.forEach { p ->
            while (chain.size >= 2 && cross(chain[chain.size - 2], chain.last(), p) <= 0) {
                chain.removeAt(chain.lastIndex)
            }
            chain += p
        }
        return chain.dropLast(1)
    }
    return half(sorted) + half(sorted.reversed())
}

// The shoelace formula.
private fun area(polygon: List<Pair<Int, Int>>): Double = abs(
    polygon.indices.sumOf { i ->
        val (x1, y1) = polygon[i]
        val (x2, y2) = polygon[(i + 1) % polygon.size]
        x1.toLong() * y2 - x2.toLong() * y1
    }
) / 2.0

private fun IntRange.center() = (first + last) / 2

private fun distance(a: Int, b: Int) =
    listOf(16, 8, 0).sumOf { shift -> abs((a shr shift and 0xFF) - (b shr shift and 0xFF)) }

private fun px(dp: Int) = (dp * PxPerDp).toInt()

// measuringPaparazzi's Pixel 6 Pro: 3.5 px a dp; tall enough for the whole screen.
private const val PxPerDp = 3.5
private const val ScreenHeight = 7_500

// The rows, the lock's delay among them: the currency, export, backup and import, and from the
// theme to deleting the data.
private const val Rows = 20

// The rows' margin from the screen's sides; how tall a row is at least, under which a block is
// something else; the gap that ends an icon, narrower than the one before its text.
private const val BlockMargin = 16
private const val RowMinHeight = 40
private const val IconGap = 3

// Channels' sum away from a color: the page's slight shades, an icon's ink and its edges' blend; the
// pixels kept off a row's edges.
private const val Page = 12
private const val Ink = 150
private const val Inset = 6

// How far from the median an icon's size can be: sizes are whole dp, and two drawings never quite
// match.
private const val Tolerance = 0.08
