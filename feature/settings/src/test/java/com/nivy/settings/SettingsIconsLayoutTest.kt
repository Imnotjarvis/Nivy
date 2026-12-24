package com.nivy.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.outlineSide
import com.nivy.ui.testing.runs
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.awt.image.BufferedImage
import kotlin.math.abs

/**
 * Settings' icons look about as big as each other: the outline of each one's drawing, its convex
 * hull, covers about as much as the others' do, as Material's icon keylines give a circle, a
 * square and a long shape about the same area. Measured on the whole screen as it's drawn, with
 * each of the theme row's icons, and with the lock's delay row showing.
 */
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
                    UI(state = SampleSettingsState.copy(currentTheme = theme, lockApp = true), onEvent = {})
                }
            }
        }

        // then
        val sizes = frame!!.iconSizes()
        assertEquals("rows", Rows, sizes.size)
        // The lower of the two in the middle where the rows are even in number.
        val median = sizes.map { it.second }.sorted()[(sizes.size - 1) / 2]
        val off = sizes.filter { (_, size) -> abs(size / median - 1) > Tolerance }
        assertEquals(
            "icons more than ${(Tolerance * 100).toInt()}% off the median, ${"%.1f".format(median)} dp",
            "",
            off.joinToString { (row, size) -> "row $row: ${"%.1f".format(size)} dp" },
        )
    }
}

// Each row's icon, top to bottom, and its size: the side of a square as big as its outline, in
// dp. A panel is a block of the screen; its rows' icons, the drawings in its icon column, each
// farther from the next than a drawing's own gaps are.
private fun BufferedImage.iconSizes(): List<Pair<Int, Double>> {
    val page = getRGB(1, height / 3)
    val inPanels = px(PanelMargin + ClearOfCorners)
    val rows = (0 until height).filter { y -> colorDistance(getRGB(inPanels, y), page) > Page }
    val panels = rows.runs().filter { it.last - it.first >= px(RowMinHeight) }
    val icons = panels.flatMap { panel -> icons(panel, getRGB(inPanels, panel.center())) }
    return icons.mapIndexed { index, (rows, background) -> index + 1 to iconSize(rows, background) }
}

// The rows of [panel] each of its icons is drawn on, with the panel's color.
private fun BufferedImage.icons(panel: IntRange, background: Int): List<Pair<IntRange, Int>> {
    val ink = (panel.first + Inset..panel.last - Inset).filter { y ->
        IconColumn.any { x -> colorDistance(getRGB(x, y), background) > Ink }
    }
    val icons = mutableListOf<IntRange>()
    for (y in ink) {
        val last = icons.lastOrNull()
        if (last != null && y - last.last <= px(IconGap)) icons[icons.lastIndex] = last.first..y else icons += y..y
    }
    return icons.map { it to background }
}

private fun BufferedImage.iconSize(rows: IntRange, background: Int): Double {
    val corners = IconColumn.flatMap { x ->
        val ink = rows.filter { y -> colorDistance(getRGB(x, y), background) > Ink }
        if (ink.isEmpty()) {
            emptyList()
        } else {
            listOf(x to ink.first(), x to ink.last() + 1, x + 1 to ink.first(), x + 1 to ink.last() + 1)
        }
    }
    return outlineSide(corners) / PxPerDp
}

private fun IntRange.center() = (first + last) / 2

private fun px(dp: Int) = (dp * PxPerDp).toInt()

// Tall enough for the whole screen.
private const val ScreenHeight = 11_000

// The rows, the lock's delay among them: five under Money and dates, twelve under Appearance, three
// under Adding transactions, three under Privacy, two under Insights, one under Notifications and
// five under Your data.
private const val Rows = 31

// The panels' margin from the screen's sides; how far in from its side a panel's height is read, past
// most of its corners' curve, which would leave too little of a row alone in its panel, and short of
// its icons; how tall a row is at least, under which a block is something else; the gap that ends an
// icon, wider than a drawing's own gaps and narrower than the room between two rows' icons.
private const val PanelMargin = 16
private const val ClearOfCorners = 12
private const val RowMinHeight = 40
private const val IconGap = 8

// Where the rows' icons are drawn, in px: their slot, 4 dp in from the panel's side and 48 dp wide,
// short of the names 4 dp after it.
private val IconColumn = px(PanelMargin + 4) until px(PanelMargin + 4 + 48)

// Channels' sum away from a color: the page's slight shades, an icon's ink and its edges' blend; the
// pixels kept off a row's edges.
private const val Page = 12
private const val Ink = 150
private const val Inset = 6

// How far from the median an icon's size can be: they're all drawn at one size, which two drawings
// never fill quite the same.
private const val Tolerance = 0.08
