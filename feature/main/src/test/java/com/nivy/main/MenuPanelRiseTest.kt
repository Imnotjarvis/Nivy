package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.Theme
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * On the pill-shaped bar and on the classic one, the add menu's panel rises out of the bar, as the
 * island grows into its menu: once it's solid, 60 ms after the tap, its top edge is still under
 * halfway up from the bar's, it only rises from frame to frame, and 200 ms after the tap it's where
 * the open menu has it, above Add planned payment. Its fill reaches the screen's sides and bottom
 * all along. Measured on frames 20 ms apart, the + tapped as the frames start: the panel's top is
 * the first row that's the menu's surface most of the way across, the page above it dimmed.
 */
class MenuPanelRiseTest {
    private val frames = mutableListOf<BufferedImage>()
    private var surface = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @After
    fun pill() {
        AppBottomBar.style = BottomBarStyle.PILL
    }

    @Test
    fun `on the pill-shaped bar, the panel rises out of the bar`() = assertRises(BottomBarStyle.PILL)

    @Test
    fun `on the classic bar, the panel rises out of the bar`() = assertRises(BottomBarStyle.CLASSIC)

    private fun assertRises(style: BottomBarStyle) {
        // given
        AppBottomBar.style = style

        // when
        record()

        // then
        val opening = frames.indexOfFirst { it.getRGB(2, 2) != frames.first().getRGB(2, 2) }
        assertTrue("$style: the page dims as the menu opens", opening > 0)
        val bar = frames.first().height - px(BarHeight)
        val open = frames.last().panelTop()!!
        val travel = bar - open
        assertTrue(
            "$style: open, the panel holds Add planned payment above the bar: ${travel / PxPerDp} dp",
            travel / PxPerDp > MinRise,
        )

        // The panel's fill fades in over the menu's first quarter, which the easing reaches between
        // 40 and 60 ms in: from then it's solid, and its top is there to measure.
        val tops = frames.drop(opening).map { it.panelTop() }
        val solid = tops.indexOfFirst { it != null }
        assertEquals("$style: the first frame the panel is solid in (ms in)", SolidMillis, (solid + 1) * FrameMillis)
        val risen = (bar - tops[solid]!!) / travel.toDouble()
        assertTrue(
            "$style: $SolidMillis ms in, the panel's top has left the bar and is under halfway up: $risen of the way",
            risen > Started && risen < Halfway,
        )
        var top = tops[solid]!!
        tops.drop(solid).forEachIndexed { index, next ->
            val at = "$style, ${(solid + index + 1) * FrameMillis} ms in"
            assertTrue("$at: the panel's top only rises, ${next ?: "none"} after $top px", next != null && next <= top)
            top = next!!
        }
        val done = tops[OpenMillis / FrameMillis - 1]!!
        assertEquals("$style: $OpenMillis ms in, the panel's top (px)", open.toDouble(), done.toDouble(), Edge)

        // Its sides and bottom are the screen's: below its corners, its fill at both edges; along
        // the bottom, at the start, clear of the menu's buttons.
        frames.drop(opening + solid).forEachIndexed { index, frame ->
            val at = "$style, ${(solid + index + 1) * FrameMillis} ms in"
            val row = frame.panelTop()!! + px(BelowCorners)
            assertEquals("$at: the panel's fill at the screen's start", surface, frame.getRGB(1, row))
            assertEquals("$at: its fill at the screen's end", surface, frame.getRGB(frame.width - 2, row))
            val bottom = frame.getRGB(px(BottomStart), frame.height - 2)
            assertEquals("$at: its fill at the screen's bottom", surface, bottom)
        }
    }

    // Home's bar, its + tapped once the first frame is drawn.
    private fun record() {
        frames.clear()
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            NivyPreview(theme = Theme.LIGHT) {
                surface = MaterialTheme.colorScheme.surface.toArgb()
                var expanded by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    withFrameNanos {}
                    expanded = true
                }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    SampleBottomBar(expanded = expanded)
                }
            }
        }
    }

    // The first row, from above the open menu down, that's the panel's fill most of the way across:
    // none while the panel is still fading in, or closed.
    private fun BufferedImage.panelTop(): Int? =
        (height - px(Lower) until height).firstOrNull { y ->
            (0 until width).count { x -> getRGB(x, y) == surface } >= width * MostOfTheWay
        }

    private fun px(dp: Int) = (dp * PxPerDp).toInt()
}

// 20 ms a frame, the menu open well within the time.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 400L
private const val SolidMillis = 60
private const val OpenMillis = 200

// In dp: the bar's height; how far up from the bottom the panel is looked for; how far the panel
// rises at least, to hold Add planned payment; how far below its top its fill is looked at, under
// its corners, and how far from the screen's start along the bottom, before the menu's buttons.
private const val BarHeight = 80
private const val Lower = 300
private const val MinRise = 40.0
private const val BelowCorners = 40
private const val BottomStart = 4

// A row is the panel's when this much of it is the panel's fill: the rest is what the panel holds.
private const val MostOfTheWay = 0.6

// 60 ms in, the easing has the menu a little over a third of the way: its panel's top has left the
// bar, and isn't yet halfway up. A panel that fades in whole is all the way up from its first frame.
private const val Started = 0.2
private const val Halfway = 0.5

// A pixel's blend on an edge.
private const val Edge = 1.5
