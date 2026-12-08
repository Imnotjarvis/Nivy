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
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * On the island, the add menu grows out of the island: its panel is drawn over it, the same sides
 * and bottom, and only its top edge rises, from the island's to above what the menu holds. The
 * tabs fade on it, and the menu's buttons come out from behind the + to end level with the x, 8 dp
 * apart, from 8 dp inside the island's start to 8 dp before the +. Measured on frames 20 ms apart,
 * the + tapped as the frames start: the island and the panel are their fill's pixels.
 */
class IslandMenuTest {
    private val frames = mutableListOf<BufferedImage>()
    private var surface = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Before
    fun island() {
        AppBottomBar.style = BottomBarStyle.ISLAND
    }

    @After
    fun pill() {
        AppBottomBar.style = BottomBarStyle.PILL
    }

    @Test
    fun `the panel grows out of the island, its top edge alone rising`() {
        // when
        record()

        // then
        val island = frames.first().panel()
        val opening = frames.indexOfFirst { it.getRGB(2, 2) != frames.first().getRGB(2, 2) }
        assertTrue("the page dims as the menu opens", opening > 0)
        var top = island.top
        frames.drop(opening).forEachIndexed { index, frame ->
            val at = "${(index + 1) * FrameMillis} ms in"
            val panel = frame.panel()
            assertEquals("$at: the panel's start (px)", island.left.toDouble(), panel.left.toDouble(), Edge)
            assertEquals("$at: its end (px)", island.right.toDouble(), panel.right.toDouble(), Edge)
            assertEquals("$at: its bottom (px)", island.bottom.toDouble(), panel.bottom.toDouble(), Edge)
            assertTrue("$at: its top only rises, ${panel.top} px after $top px", panel.top <= top)
            top = panel.top
        }
        // 20 ms into 200, the easing has covered under 3% of the way: the panel is the island's
        // outline, a dp or two taller.
        val first = frames[opening].panel()
        assertEquals("the first frame's panel's top (dp)", island.top / PxPerDp, first.top / PxPerDp, FirstRise)
        val rise = (island.top - frames.last().panel().top) / PxPerDp
        assertTrue("open, the panel holds Add planned payment above the island: $rise dp", rise > MinRise)
    }

    @Test
    fun `the tabs fade on the panel`() {
        // when
        record()

        // then: Home's tint, 4 dp inside its block's start, fades to the panel's fill, looked at until
        // the menu's first button nears it; the first frame that dims is 20 ms in
        val opening = frames.indexOfFirst { it.getRGB(2, 2) != frames.first().getRGB(2, 2) }
        val closed = frames.first().homeTint()
        var last = closed
        (0..TintFrames).forEach { index ->
            val tinted = frames[opening + index].homeTint()
            val millis = (index + 1) * FrameMillis
            assertTrue("$millis ms in: the tint fades, $tinted after $last", tinted <= last + Rounding)
            last = tinted
        }
        val midway = frames[opening + MidwayFrame].homeTint()
        assertTrue(
            "${(MidwayFrame + 1) * FrameMillis} ms in, the tint is partly there: $midway of $closed",
            midway > closed * Partly.start && midway < closed * Partly.endInclusive,
        )
    }

    @Test
    fun `the menu's buttons end level with the x, sharing the island's row`() {
        // when
        record()

        // then
        val image = frames.last()
        // Clear of the island's corner, a dp from the x's end and bottom.
        val row = image.height - px(IslandMargin + BarHeight - 6) until image.height - px(IslandMargin * 2)
        val x = image.bounds(image.width - px(PlusRegion) until image.width - px(BlockMargin + Inset - 1), row) {
            colorDistance(it, surface) > Far
        }!!
        val y = x.top + px(ButtonFillRow)
        val buttons = image.inkRuns(
            xs = px(Start) until x.left,
            ys = y..y,
            background = surface,
            join = 0,
        )
        assertEquals("buttons in the row", 3, buttons.size)
        val start = buttons.first().first / PxPerDp
        assertEquals("the first one's start (dp)", (BlockMargin + Inset).toDouble(), start, Tolerance)
        val beforeX = (x.left - buttons.last().last - 1) / PxPerDp
        assertEquals("from the last one to the x (dp)", Inset.toDouble(), beforeX, Tolerance)
        buttons.zipWithNext().forEach { (a, b) ->
            assertEquals("between two buttons (dp)", Inset.toDouble(), (b.first - a.last - 1) / PxPerDp, Tolerance)
            assertEquals("their widths (px)", a.width.toDouble(), b.width.toDouble(), Edge)
        }
        buttons.forEach { button ->
            val column = button.center.toInt()
            fun far(y: Int) = colorDistance(image.getRGB(column, y), surface) > Far
            val top = (x.top - px(Above) until x.bottom).first(::far)
            val bottom = (x.bottom + px(Below) downTo x.top).first(::far)
            assertEquals("a button's top, the x's (px)", x.top.toDouble(), top.toDouble(), Edge)
            assertEquals("its bottom, the x's (px)", x.bottom.toDouble(), bottom.toDouble(), Edge)
        }
    }

    // Home's bar, its + tapped once the first frame is drawn.
    private fun record() {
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

    // The island's fill, or the panel's over it: their pixels in the screen's lower part.
    private fun BufferedImage.panel() = bounds(0 until width, lowerPart()) { it == surface }!!

    private fun BufferedImage.lowerPart() = height - px(Lower) until height

    // How far from the panel's fill Home's block is, 4 dp inside its start, halfway up the island.
    private fun BufferedImage.homeTint(): Int =
        colorDistance(getRGB(px(BlockMargin + Inset + 4), height - px(IslandMargin + BarHeight / 2)), surface)

    private fun px(dp: Int) = (dp * PxPerDp).toInt()
}

// 20 ms a frame, the menu open well within the time.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 400L

// In dp: the blocks' margin, the island's margin from the bottom, its height, what's inside it 8 dp
// in; where the buttons are looked for, from inside the island's start; the row through their
// fill, below their corners and above their icons; how far above and below the x their edges are
// looked for, and how far from the screen's end the x is; how far the panel rises at least, to hold
// Add planned payment.
private const val BlockMargin = 16
private const val IslandMargin = 8
private const val BarHeight = 80
private const val Inset = 8
private const val Start = 18
private const val ButtonFillRow = 10
private const val Above = 6
private const val Below = 6
private const val PlusRegion = 90
private const val Lower = 300
private const val MinRise = 40.0

// The tint is looked at until the first button nears it, 160 ms in; 60 ms in, the easing is a
// third of the way, and the tabs about two thirds there.
private const val TintFrames = 7
private const val MidwayFrame = 2
private val Partly = 0.1..0.9

// A channel's sum away from the panel's fill that's a button's or the x's; a pixel's blend on an
// edge; a rounding in a blended color; room on an edge in dp, and on the first frame's top.
private const val Far = 90
private const val Edge = 1.5
private const val Rounding = 2
private const val Tolerance = 0.5
private const val FirstRise = 3.0
