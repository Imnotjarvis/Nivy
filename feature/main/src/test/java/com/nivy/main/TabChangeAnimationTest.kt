package com.nivy.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Green
import com.nivy.design.system.colors.Nivy
import com.nivy.home.MoreMenu
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.MainTab
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Changing tabs animates, as Material's fade through: the old page fades out first, then the new
 * one fades in, growing to its size from a little smaller. On the bar, the tab's icon takes its new
 * color over 200 ms and pops: bigger, then back; the + stays in the accent. Home's menu
 * arrow, drawn beside its page's content to stay over the menu, fades with the page. Measured on
 * frames 20 ms apart, Accounts chosen on Home as the frames start.
 */
class TabChangeAnimationTest {
    private val frames = mutableListOf<BufferedImage>()
    private var page = 0
    private var tray = 0
    private var grey = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `the old page fades out, then the new one fades in, growing`() {
        // when
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            NivyPreview(theme = Theme.LIGHT) {
                page = MaterialTheme.colorScheme.background.toArgb()
                TabPages(tab = changingTab()) { shown, content ->
                    Box(content.fillMaxSize().background(if (shown == MainTab.HOME) OldPage else NewPage))
                }
            }
        }

        // then
        val new = NewPage.toArgb()
        val change = frames.indexOfFirst { it.middle() != OldPage.toArgb() }
        assertTrue("the page changes", change > 0)
        val fading = mix(frames.after(change, 40).middle())
        assertTrue("40 ms in, the old page is fading: $fading", fading.old in Partly)
        assertTrue("40 ms in, the new page isn't there yet: $fading", fading.new < None)
        val growing = frames.after(change, 100)
        val middle = mix(growing.middle())
        assertTrue("100 ms in, the old page is gone: $middle", middle.old < None)
        assertTrue("100 ms in, the new page is fading in: $middle", middle.new in Partly)
        assertTrue("100 ms in, it's smaller than the screen", mix(growing.getRGB(2, 2)).new < None)
        val done = frames.after(change, 360)
        assertTrue("360 ms in, the new page fills the screen", done.middle() == new && done.getRGB(2, 2) == new)
    }

    @Test
    fun `a change is over 200 ms after it starts`() {
        // when
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            NivyPreview(theme = Theme.LIGHT) {
                TabPages(tab = changingTab()) { shown, content ->
                    Box(content.fillMaxSize().background(if (shown == MainTab.HOME) OldPage else NewPage))
                }
            }
        }

        // then
        val change = frames.indexOfFirst { it.middle() != OldPage.toArgb() }
        assertTrue("the page changes", change > 0)
        val rest = frames.last()
        val done = frames.after(change, 200)
        assertTrue(
            "200 ms in, the new page is drawn as at rest",
            done.getRGB(0, 0, done.width, done.height, null, 0, done.width)
                .contentEquals(rest.getRGB(0, 0, rest.width, rest.height, null, 0, rest.width)),
        )
    }

    @Test
    fun `Home's menu arrow fades out with its page`() {
        // when
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            NivyPreview(theme = Theme.LIGHT) {
                page = MaterialTheme.colorScheme.background.toArgb()
                TabPages(tab = changingTab()) { shown, content ->
                    if (shown == MainTab.HOME) {
                        MoreMenu(expanded = false, headerExpanded = true, setExpanded = {}, arrowModifier = content)
                    }
                }
            }
        }

        // then
        val (x, y) = frames.first().arrowInk()
        val ink = frames.first().getRGB(x, y)
        assertTrue("the arrow is drawn: ${ink.hex()}", colorDistance(ink, page) > Clear)
        val change = frames.indexOfFirst { it.getRGB(x, y) != ink }
        assertTrue("the arrow changes", change > 0)
        val fading = frames.after(change, 40).getRGB(x, y)
        assertTrue(
            "40 ms in, the arrow is fading: ${fading.hex()}",
            colorDistance(fading, ink) > Clear && colorDistance(fading, page) > Clear,
        )
        val gone = frames.after(change, 160).getRGB(x, y)
        assertTrue("160 ms in, it's gone: ${gone.hex()}", colorDistance(gone, page) < Clear)
    }

    // How much of each page [color] has, over the page's color: the least squares of
    // color = page + old (OldPage - page) + new (NewPage - page), channel by channel.
    private fun mix(color: Int): Mix {
        fun channels(c: Int) = listOf(16, 8, 0).map { (c shr it and 0xFF).toDouble() }
        val base = channels(page)
        val (v, u1, u2) = listOf(color, OldPage.toArgb(), NewPage.toArgb()).map { c ->
            channels(c).zip(base) { a, b -> a - b }
        }
        fun dot(a: List<Double>, b: List<Double>) = a.zip(b) { x, y -> x * y }.sum()
        val (a11, a12, a22) = Triple(dot(u1, u1), dot(u1, u2), dot(u2, u2))
        val det = a11 * a22 - a12 * a12
        return Mix(
            old = (dot(u1, v) * a22 - a12 * dot(u2, v)) / det,
            new = (a11 * dot(u2, v) - a12 * dot(u1, v)) / det,
        )
    }

    private data class Mix(val old: Double, val new: Double) {
        override fun toString() = "%.2f old, %.2f new".format(old, new)
    }

    @Test
    fun `the tab's icon fades to its color and pops, the + stays in the accent`() {
        // when
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            NivyPreview(theme = Theme.LIGHT) {
                tray = MaterialTheme.colorScheme.surface.toArgb()
                grey = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    SampleBottomBar(tab = changingTab())
                }
            }
        }

        // then
        val green = Green.toArgb()
        val before = frames.first()
        val after = frames.last()
        val change = frames.indexOfFirst { it.icon().ink != before.icon().ink }
        assertTrue("the icon changes", change > 0)
        frames.forEachIndexed { index, frame ->
            assertTrue(
                "frame $index: the + is the accent: ${frame.plus().hex()}",
                colorDistance(frame.plus(), Nivy.toArgb()) < Clear,
            )
        }
        assertTrue("after, the icon is green", colorDistance(after.icon().ink, green) < Clear)
        val fading = frames.after(change, 80)
        assertTrue(
            "80 ms in, the icon is between grey and green: ${fading.icon().ink.hex()}",
            colorDistance(fading.icon().ink, grey) > Clear && colorDistance(fading.icon().ink, green) > Clear,
        )
        val popped = (1..PopFrames).maxOf { frames.after(change, it * FrameMillis).icon().width }
        assertTrue(
            "the icon pops: $popped px at most, ${before.icon().width} px at rest",
            popped >= before.icon().width * MinPop,
        )
        assertTrue("it settles to its size", abs(after.icon().width - before.icon().width) <= 2)
    }

    // Home's, then Accounts', once the first frame is drawn.
    @androidx.compose.runtime.Composable
    private fun changingTab(): MainTab {
        var tab by remember { mutableStateOf(MainTab.HOME) }
        LaunchedEffect(Unit) {
            withFrameNanos {}
            tab = MainTab.ACCOUNTS
        }
        return tab
    }

    // The frame [millis] after the one at [index].
    private fun List<BufferedImage>.after(index: Int, millis: Int) =
        this[(index - 1 + millis / FrameMillis).coerceAtMost(lastIndex)]

    private fun BufferedImage.middle() = getRGB(width / 2, height / 2)

    // Where Home's arrow is darkest: its sign's ink, in the header's row at the screen's end.
    private fun BufferedImage.arrowInk(): Pair<Int, Int> {
        val xs = width - px(ArrowEnd + ArrowSize) until width - px(ArrowEnd)
        val ys = px(ArrowTop) until px(ArrowTop + ArrowSize)
        return xs.flatMap { x -> ys.map { y -> x to y } }.maxBy { (x, y) -> colorDistance(getRGB(x, y), page) }
    }

    // The + button's fill: inside it, by its top left corner, clear of the + itself.
    private fun BufferedImage.plus() =
        getRGB(width - px(PlusEnd + PlusSize - PlusInset), height - px(PlusBottom + PlusSize - PlusInset))

    // Accounts' icon, in the tray's second quarter: the width of its ink, and the color furthest
    // from the tray's. Chosen, it sits on a pill of its tint: its ink is what's far from the tray's
    // color, the pill's as far as it has faded in, and each blend of the two along the pill's edge.
    private fun BufferedImage.icon(): Icon {
        val left = px(TrayStart + TabWidth)
        val xs = left until left + px(TabWidth)
        val ys = height - px(BarHeight - TrayInset) until height - px(TrayInset)
        val pill = getRGB(left + px(PillProbe), height - px(BarHeight / 2))
        val behind = (0..BlendSteps).map { step -> blend(tray, pill, step.toDouble() / BlendSteps) }
        val isInk = { pixel: Int -> behind.all { colorDistance(pixel, it) > Clear } }
        val ink = xs.flatMap { x -> ys.map { y -> getRGB(x, y) } }.filter(isInk)
        val columns = xs.filter { x -> ys.any { y -> isInk(getRGB(x, y)) } }
        return Icon(width = columns.size, ink = ink.maxBy { colorDistance(it, tray) })
    }

    // [a] taken [share] of the way to [b], channel by channel.
    private fun blend(a: Int, b: Int, share: Double): Int =
        listOf(16, 8, 0).sumOf { shift ->
            val from = a shr shift and 0xFF
            val to = b shr shift and 0xFF
            (from + (to - from) * share).roundToInt() shl shift
        }

    private class Icon(val width: Int, val ink: Int)

    private fun Int.hex() = "#%06X".format(this and 0xFFFFFF)

    private fun px(dp: Double) = (dp * PxPerDp).toInt()
}

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 800L

// Two pages' colors, far from each other and from the page's.
private val OldPage = Color(0xFFD0342C)
private val NewPage = Color(0xFF2C5BD0)

// A channel's sum away from a color that still counts as it, and over which colors differ.
private const val Clear = 40

// How much of a page counts as none of it, and as part of it.
private const val None = 0.05
private val Partly = 0.05..0.95

// The pop, looked for over the first 400 ms: a tenth bigger at least.
private const val PopFrames = 20
private const val MinPop = 1.1

// The bar: 80 dp, its tray 8 dp in from its top and bottom, from 16 dp in to 92 dp before the
// screen's end, a quarter of it each tab's; the +, 64 dp, 16 dp from the end and 8 dp from the
// bottom, looked at 14 dp inside its corner.
private const val BarHeight = 80.0
private const val TrayInset = 8.0
private const val TrayStart = 16.0
private const val TabWidth = (1440 / PxPerDp - 16 - 92) / 4
private const val PlusEnd = 16.0
private const val PlusBottom = 8.0
private const val PlusSize = 64.0
private const val PlusInset = 14.0

// Inside Accounts' pill, 16 dp into its tab, clear of its icon even as it pops; the blends of the
// tray's color and the pill's, looked at in tenths.
private const val PillProbe = 16.0
private const val BlendSteps = 10

// Home's arrow: 48 dp, in the header's row 20 dp from the top, 24 dp from the screen's end.
private const val ArrowTop = 20.0
private const val ArrowEnd = 24.0
private const val ArrowSize = 48.0
