package com.nivy.ui.testing

import org.junit.Assert.assertEquals
import java.awt.image.BufferedImage
import kotlin.math.abs

/**
 * A page's header, as [measuringPaparazzi] draws it, in dp from the screen's top and edges: the
 * round button at its top right, and the first letter of its title.
 *
 * The button is the first pixel down the column 48 dp from the right edge that isn't the page's
 * color, and then the blob of its fill around it; the letter, the first run of columns from the
 * left edge with ink in the header's rows, and in those columns the topmost run of rows.
 */
class PageHeader private constructor(
    val buttonTop: Double,
    val buttonBottom: Double,
    val buttonRight: Double,
    val buttonWidth: Double,
    val letterLeft: Double?,
    val letterMiddle: Double?,
) {
    val buttonHeight get() = buttonBottom - buttonTop
    val buttonMiddle get() = (buttonTop + buttonBottom) / 2

    /**
     * Asserts that the header sits where every page of the main screen has it, Home's and its
     * tabs': its round button 48 dp across, 24 dp from the right edge, its top 20 dp below the
     * screen's (the status bar's, which isn't drawn here); and, unless [hasTitle] is false, the
     * title 24 dp from the left edge, its first letter centered on the button.
     */
    fun assertMainScreenHeader(hasTitle: Boolean = true) {
        assertEquals("the button's top (dp)", HeaderTop, buttonTop, Tolerance)
        assertEquals("the button's height (dp)", ButtonSize, buttonHeight, Tolerance)
        assertEquals("the button's width (dp)", ButtonSize, buttonWidth, Tolerance)
        assertEquals("the button's room to the right edge (dp)", PageMargin, buttonRight, Tolerance)
        if (hasTitle) {
            assertEquals("the title's room to the left edge (dp)", PageMargin, letterLeft!!, SideBearing)
            assertEquals("the title's first letter's middle (dp)", buttonMiddle, letterMiddle!!, Tolerance)
        }
    }

    companion object {
        fun measure(image: BufferedImage): PageHeader {
            val page = image.getRGB(2, 2)
            val x = image.width - px(ButtonColumn)
            val rim = (0 until px(SearchDepth)).first { y -> distance(image.getRGB(x, y), page) > Haze }
            val fill = image.getRGB(x, rim + px(2.0))
            val blob = blob(image, x, rim + px(2.0)) { distance(it, fill) < Fill }
            val top = blob.minOf { it.second }
            val bottom = blob.maxOf { it.second } + 1
            val right = blob.maxOf { it.first } + 1
            val left = blob.minOf { it.first }
            val letter = firstLetter(image, page, rows = (top - px(Band))..(bottom + px(Band)))
            return PageHeader(
                buttonTop = dp(top),
                buttonBottom = dp(bottom),
                buttonRight = dp(image.width - right),
                buttonWidth = dp(right - left),
                letterLeft = letter?.let { dp(it.first) },
                letterMiddle = letter?.let { dp(it.second) },
            )
        }

        // The first letter's left edge and its middle, in px: the first columns with ink, and in
        // them the topmost rows with ink, so that a line under the title doesn't count.
        private fun firstLetter(image: BufferedImage, page: Int, rows: IntRange): Pair<Int, Double>? {
            val inRows = rows.first.coerceAtLeast(0)..rows.last.coerceAtMost(image.height - 1)
            fun ink(x: Int, y: Int) = distance(image.getRGB(x, y), page) > Ink
            val half = image.width / 2
            val start = (0 until half).firstOrNull { x -> inRows.any { y -> ink(x, y) } } ?: return null
            val end = (start until half).first { x -> inRows.none { y -> ink(x, y) } }
            val inkRows = inRows.filter { y -> (start until end).any { x -> ink(x, y) } }
            val first = inkRows.takeWhileIndexed { index, y -> index == 0 || y == inkRows[index - 1] + 1 }
            return start to (first.first() + first.last() + 1) / 2.0
        }

        private fun blob(image: BufferedImage, x: Int, y: Int, part: (Int) -> Boolean): List<Pair<Int, Int>> {
            val seen = HashSet<Pair<Int, Int>>()
            val queue = ArrayDeque(listOf(x to y))
            seen += x to y
            while (queue.isNotEmpty()) {
                val (cx, cy) = queue.removeFirst()
                listOf(cx + 1 to cy, cx - 1 to cy, cx to cy + 1, cx to cy - 1).forEach { next ->
                    val (nx, ny) = next
                    val inside = nx in 0 until image.width && ny in 0 until image.height
                    if (inside && next !in seen && part(image.getRGB(nx, ny))) {
                        seen += next
                        queue += next
                    }
                }
            }
            return seen.toList()
        }

        private fun <T> List<T>.takeWhileIndexed(keep: (Int, T) -> Boolean): List<T> {
            val kept = mutableListOf<T>()
            for ((index, item) in withIndex()) {
                if (!keep(index, item)) break
                kept += item
            }
            return kept
        }

        // The sum of the red, green and blue channels' differences.
        private fun distance(a: Int, b: Int) =
            listOf(Red, Green, Blue).sumOf { shift -> abs((a shr shift and Channel) - (b shr shift and Channel)) }

        private fun px(dp: Double) = (dp * PxPerDp).toInt()
        private fun dp(px: Int) = px / PxPerDp
        private fun dp(px: Double) = px / PxPerDp
    }
}

// measuringPaparazzi's Pixel 6 Pro: 3.5 px a dp.
private const val PxPerDp = 3.5

// The main screen's header, in dp: its top below the screen's, its round button's size, and the
// room on either side of the page.
private const val HeaderTop = 20.0
private const val ButtonSize = 48.0
private const val PageMargin = 24.0

// A pixel's channels: where each sits in its int, and its bits.
private const val Red = 16
private const val Green = 8
private const val Blue = 0
private const val Channel = 0xFF

// The middle of a 48 dp button 24 dp from the right edge, and how far down to look for it.
private const val ButtonColumn = 48.0
private const val SearchDepth = 140.0

// The rows around the button where the title's first letter is looked for.
private const val Band = 24.0

// A channel's sum away from a color: the button's edge from the page's, which its fill is only 35
// from in the light theme; a pixel still of the fill; and a letter's ink from the page's.
private const val Haze = 20
private const val Fill = 12
private const val Ink = 200

// Measured on drawn pixels, within one; a letter's own room before its ink, within two.
private const val Tolerance = 1.0
private const val SideBearing = 2.0
