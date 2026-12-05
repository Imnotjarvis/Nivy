package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.Theme
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.outlineSide
import com.nivy.ui.testing.runs
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.MainTab
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * The bar's tab icons look about as big as each other: each one's size, the geometric mean of its
 * outline's side (a square with the area of its drawing's convex hull) and its longer side, is
 * about the median of the four's. The outline alone makes a narrow shape as big as a square one
 * only by making it much taller, the dollar sign 29 dp beside 21 dp squares; the longer side alone
 * would let a thin shape pass as big. Measured on the bar as it's drawn, in each of its styles.
 */
@RunWith(TestParameterInjector::class)
class TabIconsLayoutTest(
    @TestParameter
    private val style: BottomBarStyle,
) {
    private var frame: BufferedImage? = null

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @Test
    fun `the tabs' icons look about as big as each other`() {
        // given
        AppBottomBar.style = style
        try {
            // when
            paparazzi.snapshot {
                NivyPreview(theme = Theme.LIGHT) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        SampleBottomBar()
                    }
                }
            }
        } finally {
            AppBottomBar.style = BottomBarStyle.PILL
        }

        // then
        val icons = frame!!.icons(style)
        assertEquals("$style: icons found on the bar", MainTab.entries.size, icons.size)
        val sizes = MainTab.entries.zip(icons) { tab, icon -> tab to icon.size }
        val sorted = sizes.map { it.second }.sorted()
        val median = (sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2
        val off = sizes.filter { (_, size) -> abs(size / median - 1) > Tolerance }
        assertEquals(
            "$style: icons more than ${(Tolerance * 100).toInt()}% off the median, ${"%.1f".format(median)} dp",
            "",
            off.joinToString { (tab, size) -> "$tab: ${"%.1f".format(size)} dp" },
        )
    }
}

// An icon's ink, in dp: its width and height, and the side of a square with its outline's area.
private class Icon(val width: Double, val height: Double, val outline: Double) {
    val size get() = sqrt(outline * max(width, height))
}

// The tabs' icons, start to end: in a band across the middle of the bar, clear of its top edge
// and of the tray's corners, from the start of the tabs to before the +, the runs of columns with
// ink, pixels far from the fill behind the tabs, joined where they're closer than an icon's gaps.
// The island floats above the screen's bottom; its selected tab, Home, has its name after its
// icon, the run after Home's.
private fun BufferedImage.icons(style: BottomBarStyle): List<Icon> {
    val bottom = if (style == BottomBarStyle.ISLAND) px(IslandMargin) else 0
    val ys = height - bottom - px(BarHeight - BandTop) until height - bottom - px(BarHeight - BandBottom)
    val xs = px(TabsStart) until width - px(TabsEnd)
    val fill = getRGB(xs.first, (ys.first + ys.last) / 2)
    val columns = xs.mapNotNull { x ->
        val ink = ys.filter { y -> colorDistance(getRGB(x, y), fill) > Ink }
        if (ink.isEmpty()) null else Triple(x, ink.first(), ink.last() + 1)
    }
    val byX = columns.associateBy { it.first }
    val runs = mutableListOf<IntRange>()
    columns.map { it.first }.runs().forEach { run ->
        val last = runs.lastOrNull()
        if (last != null && run.first - last.last <= px(JoinGap)) {
            runs[runs.lastIndex] = last.first..run.last
        } else {
            runs += run
        }
    }
    if (style == BottomBarStyle.ISLAND) runs.removeAt(1)
    return runs.map { run ->
        val inRun = run.mapNotNull { byX[it] }
        val corners = inRun.flatMap { (x, top, bottom) ->
            listOf(x to top, x to bottom, x + 1 to top, x + 1 to bottom)
        }
        Icon(
            width = (run.last + 1 - run.first) / PxPerDp,
            height = (inRun.maxOf { it.third } - inRun.minOf { it.second }) / PxPerDp,
            outline = outlineSide(corners) / PxPerDp,
        )
    }
}

private fun px(dp: Int) = (dp * PxPerDp).toInt()

// The bar's height, at the frame's bottom; the band searched for ink, from the bar's top: below
// the classic bar's selected mark and the tray's corners, above their bottom ones, and taller than
// any icon.
private const val BarHeight = 80

// The island, 8 dp above the screen's bottom.
private const val IslandMargin = 8
private const val BandTop = 24
private const val BandBottom = 56

// From the screen's start, past where the tray and the classic bar's tabs start; from its end,
// the + and the gap before it, so the tray's end.
private const val TabsStart = 20
private const val TabsEnd = 96

// Columns of an icon closer than this, a drawing's gap, are one icon: the tabs' icons are far
// further apart.
private const val JoinGap = 4

// Channels' sum away from the fill that's an icon's ink, not its edges' blend.
private const val Ink = 150

// How far from the median an icon's size can be: sizes are whole dp, and two drawings never quite
// match.
private const val Tolerance = 0.08
