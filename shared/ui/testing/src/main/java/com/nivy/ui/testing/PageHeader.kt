package com.nivy.ui.testing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import java.awt.image.BufferedImage

/**
 * Asserts that this frame, as [measuringPaparazzi] draws it, has the header where every page has it:
 * its round button 48 dp across, its top 20 dp below the screen's (the status bar's, which isn't
 * drawn here), 24 dp from the right edge, or from the left one when it's at the row's start
 * ([buttonSide]), as Home's menu button and the arrow of a page opened from another are; and, unless
 * [hasTitle] is false, the title 24 dp from the left edge, or 16 dp after the button at the row's
 * start, its first letter centered on the button.
 *
 * Measured in dp from the screen's top and edges, left to right. The button is the first pixel down
 * the column 48 dp from its edge that isn't the page's color, and then the blob of its fill around
 * it; the letter, the first run of columns with ink in the button's rows, from the left edge or from
 * the button at the row's start, and in those columns the topmost run of rows.
 */
fun BufferedImage.assertPageHeader(hasTitle: Boolean = true, buttonSide: HeaderSide = HeaderSide.End) {
    val page = getRGB(2, 2)
    val x = when (buttonSide) {
        HeaderSide.Start -> px(ButtonColumn)
        HeaderSide.End -> width - px(ButtonColumn)
    }
    val rim = (0 until px(SearchDepth)).first { y -> colorDistance(getRGB(x, y), page) > Haze }
    val fill = getRGB(x, rim + px(2.0))
    val blob = blob(this, x, rim + px(2.0)) { colorDistance(it, fill) < Fill }
    val top = blob.minOf { it.second }
    val bottom = blob.maxOf { it.second } + 1
    val right = blob.maxOf { it.first } + 1
    val left = blob.minOf { it.first }
    val titleSide = if (buttonSide == HeaderSide.Start) right else 0
    val letter = firstLetter(this, page, rows = top until bottom, from = titleSide)
    val buttonTop = dp(top)
    val buttonBottom = dp(bottom)
    val (edge, buttonRoom) = when (buttonSide) {
        HeaderSide.Start -> "left" to dp(left)
        HeaderSide.End -> "right" to dp(width - right)
    }
    val buttonWidth = dp(right - left)
    val letterLeft = letter?.let { dp(it.first) }
    val letterMiddle = letter?.let { dp(it.second) }
    val buttonHeight = buttonBottom - buttonTop
    val buttonMiddle = (buttonTop + buttonBottom) / 2

    assertEquals("the button's top (dp)", HeaderTop, buttonTop, Tolerance)
    assertEquals("the button's height (dp)", ButtonSize, buttonHeight, Tolerance)
    assertEquals("the button's width (dp)", ButtonSize, buttonWidth, Tolerance)
    assertEquals("the button's room to the $edge edge (dp)", PageMargin, buttonRoom, Tolerance)
    if (hasTitle) {
        val titleLeft = if (buttonSide == HeaderSide.Start) PageMargin + ButtonSize + ButtonGap else PageMargin
        assertNotNull("the title, on the button's row", letter)
        assertEquals("the title's room to the left edge (dp)", titleLeft, letterLeft!!, SideBearing)
        assertEquals("the title's first letter's middle (dp)", buttonMiddle, letterMiddle!!, Tolerance)
    }
}

/** Which end of the header's row a page's round button is at, left to right. */
enum class HeaderSide {
    Start,
    End,
}

// The first letter's left edge and its middle, in px: the first columns with ink [from] one on, and in
// them the topmost rows with ink, so that a line under the title doesn't count.
private fun firstLetter(image: BufferedImage, page: Int, rows: IntRange, from: Int): Pair<Int, Double>? {
    fun ink(x: Int, y: Int) = colorDistance(image.getRGB(x, y), page) > Ink
    val half = image.width / 2
    val start = (from until half).firstOrNull { x -> rows.any { y -> ink(x, y) } } ?: return null
    val end = (start until half).first { x -> rows.none { y -> ink(x, y) } }
    val inkRows = rows.filter { y -> (start until end).any { x -> ink(x, y) } }
    val first = inkRows.runs().first()
    return start to (first.first + first.last + 1) / 2.0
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

private fun px(dp: Double) = (dp * PxPerDp).toInt()
private fun dp(px: Number) = px.toDouble() / PxPerDp

// A page's header, in dp: its top below the screen's, its round button's size, the room on either
// side of the page, and the title's after a button at the start.
private const val HeaderTop = 20.0
private const val ButtonSize = 48.0
private const val PageMargin = 24.0
private const val ButtonGap = 16.0

// The middle of a 48 dp button 24 dp from its edge, and how far down to look for it.
private const val ButtonColumn = 48.0
private const val SearchDepth = 140.0

// A channel's sum away from a color: the button's edge from the page's, which its fill is only 35
// from in the light theme; a pixel still of the fill; and a letter's ink from the page's.
private const val Haze = 20
private const val Fill = 12
private const val Ink = 200

// Measured on drawn pixels, within one; a letter's own room before its ink, within two.
private const val Tolerance = 1.0
private const val SideBearing = 2.0
