package com.nivy.wallet.ui.theme.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.design.system.motion.PanelSolidAt
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.motion.leaveTween
import com.nivy.design.utils.PageDim
import com.nivy.ui.R
import com.nivy.ui.testing.MenuMotionTest
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.hex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.awt.image.BufferedImage

/**
 * A menu's panel grows out of the corner it's in: that corner stays put as the panel grows from 60% of its
 * size to all of it, in 200 ms. It turns solid over the first quarter of the way, then its rows fade in. Closing,
 * it does the same backwards in 150 ms, and closed, nothing of it is drawn or there to tap. At the bottom end,
 * as the add menu, and at the top start, as Home's, left to right and right to left. Measured on frames
 * 20 ms apart: the panel by its pixels lighter than the page, a color of its own under the dim; whether it's
 * solid by its fill above its first row; its rows' fade by their darkest ink; what's there to tap on its nodes.
 */
@RunWith(TestParameterInjector::class)
class MenuPanelMotionTest : MenuMotionTest<MenuPanelMotionTest.Panel>() {
    enum class Corner(val alignment: Alignment) { BottomEnd(Alignment.BottomEnd), TopStart(Alignment.TopStart) }

    /**
     * The panel on a frame: its [bounds], in px, if it's far enough from the page's color to be drawn; its
     * [fill] above its first row; its rows' darkest [ink], clear of its corners; and how many of its [rows] are
     * there to tap, by the first's.
     */
    class Panel(val bounds: Rect?, val fill: Int, val ink: Int, val rows: Int)

    private var surface = 0

    @Test
    fun `a menu's panel grows out of its corner, turns solid, then shows its rows`(
        @TestParameter corner: Corner,
        @TestParameter direction: LayoutDirection,
    ) {
        // given: where its corner is on the screen, in px
        val atRight = (corner == Corner.BottomEnd) == (direction == LayoutDirection.Ltr)
        val x = if (atRight) Phone.screenWidth - Margin * PxPerDp else Margin * PxPerDp
        val y = if (corner == Corner.BottomEnd) Phone.screenHeight - Margin * PxPerDp else Margin * PxPerDp

        // when, then
        openAndClose(direction, menu = { Menu(it, corner.alignment) }) { at, panel, shown, open ->
            assertEquals("$at: the menu's rows there to tap", if (shown > 0) 1 else 0, panel.rows)
            if (shown == 0f) assertNull("$at: the menu", panel.bounds)
            if (shown >= Measurable) {
                assertGrown(at, panel, shown, open, x, y)
                assertFaded(at, panel, shown, open)
            }
        }
    }

    // The panel [shown] of the way open, from 0 to 1, is as large as that, from 60% to all of [open]'s size, and
    // has its corner at [x], [y], where the layout has it.
    private fun assertGrown(at: String, panel: Panel, shown: Float, open: Panel, x: Double, y: Double) {
        val bounds = checkNotNull(panel.bounds) { "$at: the menu" }
        val whole = checkNotNull(open.bounds) { "the open menu" }
        val scale = StartScale + (1 - StartScale) * shown
        fun grown(edge: Float, corner: Double) = corner + scale * (edge - corner)
        assertEquals("$at: its left (px)", grown(whole.left, x), bounds.left.toDouble(), Edge)
        assertEquals("$at: its right (px)", grown(whole.right, x), bounds.right.toDouble(), Edge)
        assertEquals("$at: its top (px)", grown(whole.top, y), bounds.top.toDouble(), Edge)
        assertEquals("$at: its bottom (px)", grown(whole.bottom, y), bounds.bottom.toDouble(), Edge)
    }

    // The panel is solid from a quarter of the way, and its rows from there as dark as [open]'s, by as much of
    // the rest of the way.
    private fun assertFaded(at: String, panel: Panel, shown: Float, open: Panel) {
        val solid = shown >= PanelSolidAt
        assertEquals("$at: solid, its fill the surface: ${panel.fill.hex()}", solid, panel.fill == surface)
        if (solid) {
            assertTrue("open, its rows' ink: ${open.ink}", open.ink > Faint)
            val rows = (shown - PanelSolidAt) / (1 - PanelSolidAt)
            val drawn = panel.ink / open.ink.toDouble()
            assertEquals("$at: its rows' darkest ink, of theirs open", rows.toDouble(), drawn, Fade)
        }
    }

    @Composable
    private fun BoxWithConstraintsScope.Menu(expanded: Boolean, corner: Alignment) {
        surface = MaterialTheme.colorScheme.surface.toArgb()
        val text = MaterialTheme.colorScheme.onSurface
        val shown = animateFloatAsState(
            targetValue = if (expanded) 1f else 0f,
            animationSpec = if (expanded) appearTween() else leaveTween(),
            label = "menu",
        )
        PageDim(shown = { shown.value }, open = expanded) {}
        MenuPanel({ shown.value }, open = expanded, corner, Modifier.padding(Margin.dp)) {
            MenuRow(R.drawable.ic_search, FirstRow, text) {}
            MenuRow(R.drawable.ic_planned_payments, "Planned payments", text) {}
            MenuRow(R.drawable.ic_transfer, "Transfer", text) {}
        }
    }

    override fun measure(image: BufferedImage, root: RootForTest): Panel {
        val width = image.width
        val pixels = image.getRGB(0, 0, width, image.height, null, 0, width)
        val page = pixels.first()
        var lightest = 0
        for (pixel in pixels) lightest = maxOf(lightest, pixel.lightness())
        val half = (page.lightness() + lightest) / 2
        val bounds = if (lightest - page.lightness() > MinLightness) pixels.lighterThan(half, width) else null
        val fill = bounds?.let { pixels[(it.top.toInt() + px(TopPadding)) * width + it.center.x.toInt()] } ?: page
        val ink = bounds?.deflate(CornerRoom * PxPerDp.toFloat())?.let { inside ->
            val xs = inside.left.toInt() until inside.right.toInt()
            (inside.top.toInt() until inside.bottom.toInt()).maxOfOrNull { y ->
                xs.maxOf { x -> colorDistance(pixels[y * width + x], surface) }
            }
        } ?: 0
        val rows = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true).count { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == FirstRow } == true
        }
        return Panel(bounds, fill, ink, rows)
    }

    // The bounds of the pixels lighter than [lightness], in rows [width] pixels long.
    private fun IntArray.lighterThan(lightness: Int, width: Int): Rect {
        var (left, right) = width to 0
        var (top, bottom) = size to 0
        for (i in indices) {
            if (this[i].lightness() > lightness) {
                left = minOf(left, i % width)
                right = maxOf(right, i % width + 1)
                top = minOf(top, i / width)
                bottom = maxOf(bottom, i / width + 1)
            }
        }
        return Rect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
    }

    private fun Int.lightness() = (this shr 16 and 0xFF) + (this shr 8 and 0xFF) + (this and 0xFF)

    private fun px(dp: Int) = (dp * PxPerDp).toInt()
}

private val Phone = DeviceConfig.PIXEL_6_PRO

// The menu's first row, which says whether its rows are there.
private const val FirstRow = "Search"

// In dp: the menu's room from the screen's edges; inside the menu's top, where its fill is, in its 8 dp
// padding at 60% of its size too; how far inside its edges its rows' ink is looked for, clear of its corners.
private const val Margin = 24
private const val TopPadding = 4
private const val CornerRoom = 16

// The menu's size as it starts to grow, of its whole size.
private const val StartScale = 0.6f

// How far along it's measured at all, its fill lighter than the dim by a tenth of what it is open,
// and the least it is then, as a channels' sum; how dark its rows' ink is, open, at least.
private const val Measurable = 0.025f
private const val MinLightness = 20
private const val Faint = 300

// Room on an edge, a pixel's blend; on the rows' fade, of their ink open.
private const val Edge = 1.5
private const val Fade = 0.05
