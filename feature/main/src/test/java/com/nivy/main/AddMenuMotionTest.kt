package com.nivy.main

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.LayoutDirection
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.Theme
import com.nivy.design.system.motion.PanelSolidAt
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.awt.image.BufferedImage

/**
 * The add menu grows out of its corner by the +: that corner stays put, on the bar's top, as the
 * menu grows from 60% of its size to all of it in 200 ms, with the dim and the + turning into an x.
 * It turns solid over the first quarter of the way, then its rows fade in. Closing, it does the
 * same backwards in 150 ms, and closed, nothing of it is drawn or there to tap. On the pill-shaped bar and on
 * the classic one, left to right and right to left. Measured on frames 20 ms apart, the + tapped as
 * they start and again once the menu is open: the menu by its pixels lighter than the page, a color
 * of its own under the dim; whether it's solid by its fill above its first row; its rows' fade by
 * their darkest ink; what's there to tap on its nodes.
 */
@RunWith(TestParameterInjector::class)
class AddMenuMotionTest(
    @TestParameter
    private val style: BottomBarStyle,
    @TestParameter
    private val direction: LayoutDirection,
) {
    private val frames = mutableListOf<Frame>()
    private var first: IntArray? = null
    private var root: RootForTest? = null
    private var surface = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += measure(it) }

    @Before
    fun setStyle() {
        AppBottomBar.style = style
    }

    @After
    fun resetStyle() {
        AppBottomBar.style = BottomBarStyle.PILL
    }

    @Test
    fun `the menu grows out of its corner by the +, turns solid, then shows its rows`() {
        // when
        record()

        // then: before the tap, nothing of it is drawn or there to tap
        val opening = frames.indexOfFirst { it.page != frames.first().page }
        assertTrue("$style, $direction: the page dims as the menu opens", opening > 0)
        assertClosed("before the tap", frames[opening - 1])

        // then: open, it's all there; on its way, as far along as the easing has it
        val open = frames.after(opening, OpenMillis)
        val whole = checkNotNull(open.panel) { "$style, $direction: the open menu" }
        assertEquals("$style, $direction: open, its fill above its first row", surface, open.fill)
        assertTrue("$style, $direction: open, its rows' ink", open.ink > Faint)
        assertEquals("$style, $direction: open, its rows there to tap", 1, open.rows)
        (FrameMillis..OpenMillis step FrameMillis).forEach { millis ->
            val shown = FastOutSlowInEasing.transform(millis / OpeningMillis)
            assertShown("opening, $millis ms in", frames.after(opening, millis), shown, whole, open.ink)
        }

        // then: closing, it goes back the way it came, and once closed it's gone
        val closing = frames.indices.first { it > opening + OpenMillis / FrameMillis && frames[it].page != open.page }
        (FrameMillis until CloseMillis step FrameMillis).forEach { millis ->
            val shown = 1 - FastOutSlowInEasing.transform(millis / ClosingMillis)
            assertShown("closing, $millis ms in", frames.after(closing, millis), shown, whole, open.ink)
        }
        assertClosed("closed", frames.after(closing, CloseMillis))
    }

    // The menu [shown] of the way open, from 0 to 1: grown from 60% to [whole]'s size, out of its
    // bottom end corner, on the bar's top; solid from a quarter of the way, and its rows from there
    // as dark as [ink], open, by as much of the rest of the way. Far enough along to measure at all,
    // its fill lighter than the dim by a tenth of what it is open.
    private fun assertShown(time: String, frame: Frame, shown: Float, whole: Bounds, ink: Int) {
        val at = "$style, $direction, $time"
        assertEquals("$at: the menu's rows there to tap", 1, frame.rows)
        if (shown < Measurable) return
        val panel = checkNotNull(frame.panel) { "$at: the menu" }
        val scale = StartScale + (1 - StartScale) * shown
        // Its corner on the bar's top, as the layout has it, at its end, where it's drawn open.
        val bottom = frame.height - BarHeight * PxPerDp
        val (end, start) = when (direction) {
            LayoutDirection.Ltr -> whole.right + 1.0 to whole.left.toDouble()
            LayoutDirection.Rtl -> whole.left.toDouble() to whole.right + 1.0
        }
        val (drawnEnd, drawnStart) = when (direction) {
            LayoutDirection.Ltr -> panel.right + 1.0 to panel.left.toDouble()
            LayoutDirection.Rtl -> panel.left.toDouble() to panel.right + 1.0
        }
        assertEquals("$at: its end (px)", end, drawnEnd, Edge)
        assertEquals("$at: its start (px)", end - scale * (end - start), drawnStart, Edge)
        assertEquals("$at: its top (px)", bottom - scale * (bottom - whole.top), panel.top.toDouble(), Edge)
        val solid = shown >= PanelSolidAt
        assertEquals("$at: solid, its fill the surface: ${frame.fill.hex()}", solid, frame.fill == surface)
        if (solid) {
            val rows = (shown - PanelSolidAt) / (1 - PanelSolidAt)
            val drawn = frame.ink / ink.toDouble()
            assertEquals("$at: its rows' darkest ink, of theirs open", rows.toDouble(), drawn, Fade)
        }
    }

    // Nothing of the menu drawn, no dim, nothing of it to tap: the screen over the bar as it was
    // before the tap.
    private fun assertClosed(time: String, frame: Frame) {
        val at = "$style, $direction, $time"
        assertNull("$at: the menu", frame.panel)
        assertTrue("$at: the page as it was", frame.atRest)
        assertEquals("$at: the menu's rows there to tap", 0, frame.rows)
    }

    // Home's bar over a page of its own color, its + tapped once the first frame is drawn, and again
    // once the menu has long been open.
    private fun record() {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            NivyPreview(theme = Theme.LIGHT) {
                root = LocalView.current as RootForTest
                surface = MaterialTheme.colorScheme.surface.toArgb()
                var expanded by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    withFrameNanos {}
                    expanded = true
                    repeat(OpenFrames) { withFrameNanos {} }
                    expanded = false
                }
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().background(Page))
                        SampleBottomBar(expanded = expanded)
                    }
                }
            }
        }
    }

    // A frame [height] px tall as measured, over the bar and its hairline: the page's color,
    // in the screen's top corner; the menu, the bounds of what's lighter than the page, halfway to
    // the lightest of it, its fill, if that's far enough from the page to be drawn; the menu's fill
    // in the middle of its top padding, above its first row; its rows' darkest ink, clear of its
    // corners; how many of its rows are there to tap, by Expense's; and whether it's all as before
    // the tap.
    private class Frame(
        val height: Int,
        val page: Int,
        val panel: Bounds?,
        val fill: Int,
        val ink: Int,
        val rows: Int,
        val atRest: Boolean,
    )

    private fun measure(image: BufferedImage): Frame {
        val width = image.width
        val over = image.height - px(BarHeight + Hairline + HairlineRoom)
        val pixels = image.getRGB(0, 0, width, over, null, 0, width)
        val before = first ?: pixels.also { first = it }
        val page = pixels[Corner * width + Corner]
        val lightest = pixels.maxOf { it.lightness() }
        val half = (page.lightness() + lightest) / 2
        val panel = if (lightest - page.lightness() > MinLightness) pixels.lighterThan(half, width) else null
        val fill = panel?.let { pixels[(it.top + px(TopPadding)) * width + (it.left + it.right) / 2] } ?: page
        val ink = panel?.let { menu ->
            val room = px(CornerRoom)
            (menu.top + room until menu.bottom - room).maxOfOrNull { y ->
                (menu.left + room until menu.right - room).maxOf { x -> colorDistance(pixels[y * width + x], surface) }
            }
        } ?: 0
        val rows = root!!.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true).count { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == FirstRow } == true
        }
        return Frame(image.height, page, panel, fill, ink, rows, atRest = pixels.contentEquals(before))
    }

    // The bounds of the pixels lighter than [lightness], in rows [width] pixels long; null if none are.
    private fun IntArray.lighterThan(lightness: Int, width: Int): Bounds? {
        var bounds: Bounds? = null
        forEachIndexed { index, pixel ->
            if (pixel.lightness() > lightness) {
                val (x, y) = index % width to index / width
                bounds = bounds?.plus(x, y) ?: Bounds(x, y, x, y)
            }
        }
        return bounds
    }

    // The frame [millis] after the one at [index].
    private fun List<Frame>.after(index: Int, millis: Int) =
        this[(index - 1 + millis / FrameMillis).coerceAtMost(lastIndex)]

    private fun Int.lightness() = (this shr 16 and 0xFF) + (this shr 8 and 0xFF) + (this and 0xFF)

    private fun Int.hex() = "#%06X".format(this and 0xFFFFFF)

    private fun px(dp: Int) = (dp * PxPerDp).toInt()

    // Pixels' bounds, inclusive.
    private class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width get() = right + 1 - left
        val height get() = bottom + 1 - top

        fun plus(x: Int, y: Int) = Bounds(minOf(left, x), minOf(top, y), maxOf(right, x), maxOf(bottom, y))
    }
}

// 20 ms a frame; the menu's 200 ms open and 150 ms closed, on a frame's end, open for 300 ms between,
// all within the time.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 800L
private const val OpenMillis = 200
private const val CloseMillis = 160
private const val OpeningMillis = 200f
private const val ClosingMillis = 150f
private const val OpenFrames = 15

// A page of a color of its own, darker than the menu; the pixel its color is read at, far from
// the menu; the menu's first row, which says whether its rows are there.
private val Page = Color(0xFF2C5BD0)
private const val Corner = 2
private const val FirstRow = "Expense"

// In dp: the bar's height, the classic bar's hairline above it, and a little more, under which the
// menu isn't looked for, as the hairline is lighter than the page too: the menu's bottom, on the
// bar's top, is where the layout has it; inside the menu's top, where its fill is, in its 8 dp
// padding at 60% of its size too; how far inside its edges its rows' ink is looked for, clear of
// its corners.
private const val BarHeight = 80
private const val Hairline = 1
private const val HairlineRoom = 1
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
