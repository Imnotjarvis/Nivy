package com.nivy.main

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.theme.components.BottomBarMessage
import com.nivy.wallet.ui.theme.components.BottomBarScroll
import com.nivy.wallet.ui.theme.components.rememberBottomBarScroll
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.awt.image.BufferedImage
import kotlin.math.roundToInt

/**
 * Scrolled down, the bar slides off the screen's bottom edge in 200 ms, speeding away as Material's
 * accelerate easing does; scrolled up, it comes back in 200 ms, settling as its decelerate easing
 * does. The tabs' bar and the + slide together, and the message above them with them, keeping its
 * gap. Turned back midway, the bar goes back from where it is. In each style, measured on frames
 * 20 ms apart, the page scrolling once the first frame is drawn: the +, the bar and the message by
 * their fills' tops. The message's shadow falls on the bar, so the bar is measured without it.
 */
@RunWith(TestParameterInjector::class)
class BottomBarScrollMotionTest(
    @TestParameter
    private val style: BottomBarStyle,
) {
    private val frames = mutableListOf<Frame>()
    private var rest: IntArray? = null
    private var surface = 0
    private var messageFill = 0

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
    fun `scrolled down the bar slides away, scrolled up it comes back`() {
        // when: 24 dp down once the first frame is drawn, then, the bar gone, 12 dp up
        record(message = false, script = hideThenShow)

        // then: hiding, it speeds away, and 200 ms in it's off the screen
        val travel = travel()
        val hiding = frames.indexOfFirst { it.plus != frames.first().plus }
        assertTrue("$style: the bar hides", hiding > 0)
        assertTrue("$style, hiding, 0 ms in: drawn as at rest", frames.after(hiding, 0).atRest)
        assertSlid("hiding", hiding, 100, travel * FastOutLinearInEasing.transform(Half))
        assertTrue("$style, hiding, 200 ms in: only the page shows", frames.after(hiding, 200).pageOnly)

        // then: showing, it settles
        val showing = frames.indices.first { it > hiding + Frames200 && !frames[it].pageOnly }
        assertTrue("$style, showing, 0 ms in: only the page shows", frames.after(showing, 0).pageOnly)
        assertSlid("showing", showing, 100, travel * (1 - LinearOutSlowInEasing.transform(Half)))
        assertTrue("$style, showing, 200 ms in: drawn as at rest", frames.after(showing, 200).atRest)
        assertTogether()
    }

    @Test
    fun `turned back midway, the bar goes back from where it is`() {
        // when: 24 dp down once the first frame is drawn, then 12 dp up as the bar is halfway
        // through sliding away
        record(message = false) {
            withFrameNanos {}
            scrolled(-HideDp)
            repeat(TurnFrames) { withFrameNanos {} }
            scrolled(ShowDp)
        }

        // then: it turns where hiding had it, partway; the + stays on the screen
        val offsets = frames.map { it.plus!! - frames.first().plus!! }
        val hiding = offsets.indexOfFirst { it != 0 }
        val peak = offsets.max()
        val turned = offsets.indexOf(peak)
        val millis = (turned - hiding + 1) * FrameMillis
        assertTrue("$style: it turns midway, $millis ms in", millis in Midway)
        val hidden = FastOutLinearInEasing.transform(millis / HideMillis)
        assertEquals("$style, turning: the +'s offset (px)", travel() * hidden, peak.toDouble(), Edge)

        // then: from there it comes back as showing does, from its first frame on
        val back = offsets.indices.first { it > turned && offsets[it] < peak }
        listOf(FrameMillis, 100).forEach { after ->
            val left = 1 - LinearOutSlowInEasing.transform(after / ShowMillis)
            assertEquals(
                "$style, back, $after ms in: the +'s offset (px)",
                peak * left.toDouble(),
                offsets[back - 1 + after / FrameMillis].toDouble(),
                Edge,
            )
        }
        assertTrue("$style, back, 200 ms in: drawn as at rest", frames.after(back, 200).atRest)
        assertTogether()
    }

    @Test
    fun `the message above the bar moves with it, keeping its gap`() {
        // when
        record(message = true, script = hideThenShow)

        // then: on every frame it's as far from its place as the + is from its
        val rest = frames.first()
        frames.forEachIndexed { index, frame ->
            val plus = frame.plus ?: return@forEachIndexed
            assertEquals(
                "$style, ${index * FrameMillis} ms: the message's offset, the +'s (px)",
                (plus - rest.plus!!).toDouble(),
                (frame.message!! - rest.message!!).toDouble(),
                Edge,
            )
        }

        // then: the bar gone, it has slid as far as the bar, just above the screen's edge
        val hiding = frames.indexOfFirst { it.plus != rest.plus }
        val hidden = frames.after(hiding, 200)
        assertEquals(
            "$style, hidden: the message's offset (px)",
            travel(),
            (hidden.message!! - rest.message!!).toDouble(),
            Edge,
        )
    }

    // Home's bar, with a message above it if [message], the page's scrolling reaching them as
    // [script] has it, once composed.
    private fun record(message: Boolean, script: suspend BottomBarScroll.() -> Unit) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            NivyPreview(theme = Theme.LIGHT) {
                surface = MaterialTheme.colorScheme.surface.toArgb()
                messageFill = MaterialTheme.colorScheme.onSurface.toArgb()
                val bar = rememberBottomBarScroll()
                LaunchedEffect(bar) { bar.script() }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    SampleBottomBar(scroll = bar)
                    if (message) {
                        BottomBarMessage(
                            visible = true,
                            text = "Added Coffee, 1.20 EUR",
                            action = "Undo",
                            onAction = {},
                            hiddenFraction = { bar.hiddenFraction },
                        )
                    }
                }
            }
        }
    }

    // A frame as measured: the tops, in px, of the +'s fill, the bar's and the message's, each null
    // while it's off the screen; whether the screen's lower part is the page alone, nothing of the
    // bar left, not even its shadow; and whether it's drawn as the first frame, at rest.
    private class Frame(val plus: Int?, val bar: Int?, val message: Int?, val pageOnly: Boolean, val atRest: Boolean)

    private fun measure(image: BufferedImage): Frame {
        val width = image.width
        val pixels = image.getRGB(0, 0, width, image.height, null, 0, width)
        val first = rest ?: pixels.also { rest = it }
        val page = first[0]
        val lower = image.height - px(Lower) until image.height
        val plusColumn = width - px(PlusEnd.getValue(style) + PlusSize - PlusInset)
        val fillColumn = px(FillColumn)
        fun at(x: Int, y: Int) = pixels[y * width + x]

        // The first of a run of rows of the bar's fill: a shadow fading over the page passes through
        // that grey too, a row or two at a time.
        fun fillFrom(y: Int) =
            y + FillRun <= image.height && (y until y + FillRun).all { at(fillColumn, it) == surface }

        return Frame(
            plus = lower.firstOrNull { y -> colorDistance(at(plusColumn, y), Accent) < Near },
            bar = lower.firstOrNull(::fillFrom),
            message = lower.firstOrNull { y -> at(fillColumn, y) == messageFill },
            pageOnly = lower.all { y -> (0 until width).all { x -> at(x, y) == page } },
            atRest = pixels.contentEquals(first),
        )
    }

    // The page scrolled [dp], down below 0 or up, all of it as the page consumed it.
    private fun BottomBarScroll.scrolled(dp: Float) {
        connection.onPostScroll(Offset(0f, dp * PxPerDp.toFloat()), Offset.Zero, NestedScrollSource.UserInput)
    }

    // 24 dp down once the first frame is drawn, then, the bar gone, 12 dp up.
    private val hideThenShow: suspend BottomBarScroll.() -> Unit = {
        withFrameNanos {}
        scrolled(-HideDp)
        repeat(HiddenFrames) { withFrameNanos {} }
        scrolled(ShowDp)
    }

    // [millis] after the frame at [index]: the + and the bar [offset] px below their places.
    private fun assertSlid(at: String, index: Int, millis: Int, offset: Double) {
        val frame = frames.after(index, millis)
        val rest = frames.first()
        val plus = (frame.plus!! - rest.plus!!).toDouble()
        val bar = (frame.bar!! - rest.bar!!).toDouble()
        assertEquals("$style, $at, $millis ms in: the +'s offset (px)", offset, plus, Edge)
        assertEquals("$style, $at, $millis ms in: the bar's offset (px)", offset, bar, Edge)
    }

    // On every frame, the + is as far from its place as the bar is from its.
    private fun assertTogether() {
        val rest = frames.first()
        frames.forEachIndexed { index, frame ->
            val plus = frame.plus ?: return@forEachIndexed
            val bar = frame.bar ?: return@forEachIndexed
            assertEquals(
                "$style, ${index * FrameMillis} ms: the +'s offset, the bar's (px)",
                (bar - rest.bar!!).toDouble(),
                (plus - rest.plus!!).toDouble(),
                Edge,
            )
        }
    }

    // How far the bar slides to be off the screen, in px: its height and what else it slides past,
    // each in whole px as laid out. The test's screen has no navigation bar.
    private fun travel(): Double = (px(BarHeight) + px(Past.getValue(style))).toDouble()

    // The frame [millis] after the one at [index].
    private fun List<Frame>.after(index: Int, millis: Int) =
        this[(index - 1 + millis / FrameMillis).coerceAtMost(lastIndex)]

    // In whole px, as the layout rounds them.
    private fun px(dp: Int) = (dp * PxPerDp).roundToInt()
}

// 20 ms a frame, the bar at rest well within the time; 200 ms each way.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 700L
private const val HideMillis = 200f
private const val ShowMillis = 200f
private const val Frames200 = 10
private const val Half = 0.5f

// How far the page scrolls, in dp: down, to hide the bar; up, to show it. Frames waited with the bar
// gone before it's scrolled up, and into its hiding before it's turned back, about halfway.
private const val HideDp = 24f
private const val ShowDp = 12f
private const val HiddenFrames = 15
private const val TurnFrames = 6
private val Midway = 80..120

// In dp: the bar's height, and what else it slides past: the classic bar's hairline above it; the
// island's margin below it and its shadow, which reaches 4 dp above it.
private const val BarHeight = 80
private val Past = mapOf(BottomBarStyle.PILL to 0, BottomBarStyle.CLASSIC to 1, BottomBarStyle.ISLAND to 12)

// The +, 64 dp, looked at 14 dp inside its start, clear of its sign: 16 dp from the screen's end, on
// the island 24. The bar's and the message's fills are looked at 20 dp from the screen's start,
// inside the tray, the classic bar or the island, before their tabs and text, the bar's top as the
// first of 8 px of its fill; the screen's lower part, where they are, is its last 200 dp.
private const val PlusSize = 64
private const val PlusInset = 14
private val PlusEnd = mapOf(BottomBarStyle.PILL to 16, BottomBarStyle.CLASSIC to 16, BottomBarStyle.ISLAND to 24)
private const val FillColumn = 20
private const val FillRun = 8
private const val Lower = 200

// The accent, the + on Home, and how near its fill's pixels are to it; a pixel's blend on an edge.
private val Accent = Nivy.toArgb()
private const val Near = 40
private const val Edge = 1.5
