package com.nivy.home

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
import com.nivy.base.model.Theme
import com.nivy.design.system.motion.PanelSolidAt
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.awt.image.BufferedImage
import kotlin.math.atan2

/**
 * Home's quick access grows down out of its corner by the menu button: that corner stays put, 8 dp
 * under the button, as the menu grows from 60% of its size to all of it in 200 ms, with the dim,
 * and the button turns a quarter turn with it, clockwise, or counterclockwise right to left. The
 * menu turns solid over the first quarter of the way, then its rows fade in. Closing, it all goes
 * backwards in 150 ms, and closed, nothing of it is drawn or there to tap, the button as it was. Left
 * to right and right to left. Measured on frames 20 ms apart, the menu opened as they start and closed once
 * it has long been open: the menu by its pixels under the button lighter than the page, a color of
 * its own under the dim; whether it's solid by its fill above its first row; its rows' fade by their
 * darkest ink; what's there to tap on its nodes; how far the button has turned by the way its
 * middle line's ink spreads.
 */
@RunWith(TestParameterInjector::class)
class HomeMenuMotionTest(
    @TestParameter
    private val direction: LayoutDirection,
) {
    private val frames = mutableListOf<Frame>()
    private var first: IntArray? = null
    private var root: RootForTest? = null
    private var surface = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += measure(it) }

    @Test
    fun `the menu grows down out of its corner by the button, which turns a quarter turn with it`() {
        // when
        record()

        // then: before the tap, nothing of it is drawn or there to tap
        val opening = frames.indexOfFirst { it.page != frames.first().page }
        assertTrue("$direction: the page dims as the menu opens", opening > 0)
        assertClosed("before the tap", frames[opening - 1])

        // then: open, it's all there; on its way, as far along as the easing has it
        val open = frames.after(opening, OpenMillis)
        val whole = checkNotNull(open.panel) { "$direction: the open menu" }
        assertEquals("$direction: open, its fill above its first row", surface, open.fill)
        assertTrue("$direction: open, its rows' ink", open.ink > Faint)
        assertEquals("$direction: open, its rows there to tap", 1, open.rows)
        assertTurned("$direction: open", open, shown = 1f)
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
    // top start corner, 8 dp under the button; solid from a quarter of the way, and its rows from
    // there as dark as [ink], open, by as much of the rest of the way; the button turned as far.
    // Far enough along to measure at all, its fill lighter than the dim by a tenth of what it is
    // open.
    private fun assertShown(time: String, frame: Frame, shown: Float, whole: Bounds, ink: Int) {
        val at = "$direction, $time"
        assertEquals("$at: the menu's rows there to tap", 1, frame.rows)
        assertTurned(at, frame, shown)
        if (shown < Measurable) return
        val panel = checkNotNull(frame.panel) { "$at: the menu" }
        val scale = StartScale + (1 - StartScale) * shown
        // Its corner under the button, where the layout has it, at its start, where it's drawn open.
        val top = (ButtonTop + ButtonSize + PanelGap) * PxPerDp
        val (start, end) = when (direction) {
            LayoutDirection.Ltr -> whole.left.toDouble() to whole.right + 1.0
            LayoutDirection.Rtl -> whole.right + 1.0 to whole.left.toDouble()
        }
        val (drawnStart, drawnEnd) = when (direction) {
            LayoutDirection.Ltr -> panel.left.toDouble() to panel.right + 1.0
            LayoutDirection.Rtl -> panel.right + 1.0 to panel.left.toDouble()
        }
        assertEquals("$at: its start (px)", start, drawnStart, Edge)
        assertEquals("$at: its top (px)", top, panel.top.toDouble(), Edge)
        assertEquals("$at: its end (px)", start + scale * (end - start), drawnEnd, Edge)
        assertEquals("$at: its bottom (px)", top + scale * (whole.bottom + 1 - top), panel.bottom + 1.0, Edge)
        val solid = shown >= PanelSolidAt
        assertEquals("$at: solid, its fill the surface: ${frame.fill.hex()}", solid, frame.fill == surface)
        if (solid) {
            val rows = (shown - PanelSolidAt) / (1 - PanelSolidAt)
            val drawn = frame.ink / ink.toDouble()
            assertEquals("$at: its rows' darkest ink, of theirs open", rows.toDouble(), drawn, Fade)
        }
    }

    // The button turned [shown] of a quarter turn: clockwise, or counterclockwise right to left. Its
    // lines lie the same way half a turn on, so the turn is read within half a turn.
    private fun assertTurned(at: String, frame: Frame, shown: Float) {
        val turn = when (direction) {
            LayoutDirection.Ltr -> QuarterTurn * shown
            LayoutDirection.Rtl -> -QuarterTurn * shown
        }
        val off = ((frame.turn - turn) % HalfTurn + HalfTurn * 3 / 2) % HalfTurn - HalfTurn / 2
        assertEquals("$at: the button's turn, ${frame.turn}°, from $turn° (degrees)", 0.0, off, Degrees)
    }

    // Nothing of the menu drawn, no dim, nothing of it to tap, the button not turned: the screen as
    // it was before the tap.
    private fun assertClosed(time: String, frame: Frame) {
        val at = "$direction, $time"
        assertNull("$at: the menu", frame.panel)
        assertTrue("$at: the screen as it was", frame.atRest)
        assertEquals("$at: the menu's rows there to tap", 0, frame.rows)
        assertTurned(at, frame, shown = 0f)
    }

    // Home's quick access over a page of its own color, opened once the first frame is drawn, and
    // closed once it has long been open.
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
                        MoreMenu(expanded = expanded, setExpanded = { expanded = it })
                    }
                }
            }
        }
    }

    // A frame [height] px tall as measured: the page's color, in the screen's top corner; under the
    // button, the menu, the bounds of what's lighter than the page, halfway to the lightest of it,
    // its fill, if that's far enough from the page to be drawn; the menu's fill in the middle of its
    // top padding, above its first row; its rows' darkest ink, clear of its corners; how many of its
    // rows are there to tap, by the first's; the button's turn, in degrees clockwise; and whether it's
    // all as before the tap.
    private class Frame(
        val page: Int,
        val panel: Bounds?,
        val fill: Int,
        val ink: Int,
        val rows: Int,
        val turn: Double,
        val atRest: Boolean,
    )

    private fun measure(image: BufferedImage): Frame {
        val width = image.width
        val pixels = image.getRGB(0, 0, width, image.height, null, 0, width)
        val before = first ?: pixels.also { first = it }
        val page = pixels[Corner * width + Corner]
        val under = px(ButtonTop + ButtonSize + UnderButton) * width
        val lightest = (under until pixels.size).maxOf { pixels[it].lightness() }
        val half = (page.lightness() + lightest) / 2
        val panel = if (lightest - page.lightness() > MinLightness) pixels.lighterThan(half, width, under) else null
        val fill = panel?.let { pixels[(it.top + px(TopPadding)) * width + (it.left + it.right) / 2] } ?: page
        val ink = panel?.let { menu ->
            val room = px(CornerRoom)
            (menu.top + room until menu.bottom - room).maxOfOrNull { y ->
                (menu.left + room until menu.right - room).maxOf { x -> colorDistance(pixels[y * width + x], surface) }
            }
        } ?: 0
        val nodes = root!!.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
        val rows = nodes.count { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == FirstRow } == true
        }
        val button = nodes.single { it.config.getOrNull(SemanticsProperties.TestTag) == ButtonTag }
        val middleX = (button.positionInRoot.x + button.size.width / 2f).toInt()
        val middleY = (button.positionInRoot.y + button.size.height / 2f).toInt()
        val turn = pixels.turn(width, middleX, middleY)
        return Frame(page, panel, fill, ink, rows, turn, atRest = pixels.contentEquals(before))
    }

    // How far the lines on the button whose middle is at [middleX], [middleY] have turned, in
    // degrees clockwise, from -90 to 90: the axis the middle one's ink spreads along most, by its
    // second moments, each pixel within [InkRoom] of the middle weighed by how far it is from the
    // fill, which is read further out, where only the fill is.
    private fun IntArray.turn(width: Int, middleX: Int, middleY: Int): Double {
        val fill = this[(middleY - px(FillRoom)) * width + middleX]
        val room = px(InkRoom)
        var weight = 0.0
        var sumX = 0.0
        var sumY = 0.0
        var sumXX = 0.0
        var sumYY = 0.0
        var sumXY = 0.0
        for (dy in -room..room) {
            for (dx in -room..room) {
                if (dx * dx + dy * dy > room * room) continue
                val ink = colorDistance(this[(middleY + dy) * width + middleX + dx], fill).toDouble()
                weight += ink
                sumX += ink * dx
                sumY += ink * dy
                sumXX += ink * dx * dx
                sumYY += ink * dy * dy
                sumXY += ink * dx * dy
            }
        }
        val x = sumX / weight
        val y = sumY / weight
        val xx = sumXX / weight - x * x
        val yy = sumYY / weight - y * y
        val xy = sumXY / weight - x * y
        return Math.toDegrees(atan2(2 * xy, xx - yy) / 2)
    }

    // The bounds of the pixels lighter than [lightness], in rows [width] pixels long, from [from] on;
    // null if none are.
    private fun IntArray.lighterThan(lightness: Int, width: Int, from: Int): Bounds? {
        var bounds: Bounds? = null
        for (index in from until size) {
            if (this[index].lightness() > lightness) {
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

    private fun px(dp: Double) = (dp * PxPerDp).toInt()

    // Pixels' bounds, inclusive.
    private class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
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

// A page of a color of its own, darker than the menu; the pixel its color is read at, far from the
// menu and the button; the menu's first row, which says whether its rows are there; the button's
// tag.
private val Page = Color(0xFF2C5BD0)
private const val Corner = 2
private const val FirstRow = "Search"
private const val ButtonTag = "home_more_menu_button"

// In dp: the button's top and size, and the menu's top under it, which is where the layout has it;
// how far under the button the menu is looked for, as the button is lighter than the page too;
// inside the menu's top, where its fill is, in its 8 dp padding at 60% of its size too; how far
// inside its edges its rows' ink is looked for, clear of its corners.
private const val ButtonTop = 20.0
private const val ButtonSize = 48.0
private const val PanelGap = 8.0
private const val UnderButton = 2.0
private const val TopPadding = 4.0
private const val CornerRoom = 16.0

// In dp from the button's middle: within what only the middle of its three lines is, 18 dp long, the
// other two starting 6 dp away, however they've turned; where only its fill is, inside its edge.
private const val InkRoom = 5.0
private const val FillRoom = 16.0

// The menu's size as it starts to grow, of its whole size.
private const val StartScale = 0.6f

// How far the button turns as the menu opens, and the turn after which its lines lie the same way,
// in degrees.
private const val QuarterTurn = 90f
private const val HalfTurn = 180.0

// How far along it's measured at all, its fill lighter than the dim by a tenth of what it is open,
// and the least it is then, as a channels' sum; how dark its rows' ink is, open, at least.
private const val Measurable = 0.025f
private const val MinLightness = 20
private const val Faint = 300

// Room on an edge, a pixel's blend; on the rows' fade, of their ink open; on the button's turn, in
// degrees.
private const val Edge = 1.5
private const val Fade = 0.05
private const val Degrees = 1.0
