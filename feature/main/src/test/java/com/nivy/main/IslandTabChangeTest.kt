package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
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
import com.nivy.wallet.data.model.MainTab
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import kotlin.math.abs

/**
 * On the island, changing tabs slides the tabs to their new widths over 200 ms, the old tab's
 * block and name fading as the new one's come: no icon jumps from one frame to the next, and 200 ms
 * after the tap the bar is at rest, the new tab's name drawn whole. Measured on frames 20 ms apart:
 * the icons are the runs of columns with ink taller than a name's letters.
 */
class IslandTabChangeTest {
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
    fun `no icon jumps as the tabs slide`() {
        // when
        record { changingTab(MainTab.ACCOUNTS) }

        // then
        val icons = frames.map { it.icons() }
        icons.forEachIndexed { index, found -> assertEquals("frame $index: icons", MainTab.entries.size, found.size) }
        MainTab.entries.indices.forEach { tab ->
            // Each icon moves in step with the easing, which is at its steepest 2.73 times as steep as
            // a straight line: in a frame, a tenth of the change, at most 0.273 of the whole way, and
            // a dp for rounding and the pop. A jump would be the whole way at once.
            val travel = abs(icons.last()[tab] - icons.first()[tab])
            val bound = travel * SteepestStep + 1.0
            icons.zipWithNext().forEach { (a, b) ->
                val step = abs(b[tab] - a[tab])
                assertTrue("${MainTab.entries[tab]}'s icon moves $step dp in a frame, $bound at most", step <= bound)
            }
        }
        val accounts = abs(icons.last()[1] - icons.first()[1])
        assertTrue("Accounts' icon moves to its new place: $accounts dp", accounts > MinTravel)
    }

    @Test
    fun `a third tab chosen midway, nothing jumps`() {
        // when
        record { changingTab(MainTab.ACCOUNTS, then = MainTab.TRENDS) }

        // then: the icons move as in one change at most: no more than the most any icon goes in a
        // frame, Accounts' 36 dp at the easing's steepest, and a dp
        val icons = frames.map { it.icons() }
        icons.forEachIndexed { index, found -> assertEquals("frame $index: icons", MainTab.entries.size, found.size) }
        MainTab.entries.indices.forEach { tab ->
            icons.zipWithNext().forEach { (a, b) ->
                val step = abs(b[tab] - a[tab])
                assertTrue("${MainTab.entries[tab]}'s icon moves $step dp in a frame", step <= MaxStep)
            }
        }
    }

    @Test
    fun `200 ms after the tap the bar is at rest, the new name whole`() {
        // when
        record { changingTab(MainTab.ACCOUNTS) }

        // then: as the last frame, but for Accounts' icon, whose pop settles a little later
        val change = frames.indexOfFirst { !it.bar().contentEquals(frames.first().bar()) }
        assertTrue("the bar changes", change > 0)
        val rest = frames.last()
        val done = frames[change - 1 + ChangeMillis / FrameMillis]
        val icon = rest.icons()[1] * PxPerDp
        val popping = (icon - PopHalfWidth * PxPerDp).toInt()..(icon + PopHalfWidth * PxPerDp).toInt()
        val island = rest.height - px(IslandMargin + BarHeight) until rest.height
        val differ = (0 until rest.width).filter { it !in popping }.sumOf { x ->
            island.count { y -> done.getRGB(x, y) != rest.getRGB(x, y) }
        }
        assertEquals("pixels of the bar, Accounts' icon aside, not yet at rest 200 ms in", 0, differ)
    }

    private fun record(tab: @Composable () -> MainTab) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            NivyPreview(theme = Theme.LIGHT) {
                surface = MaterialTheme.colorScheme.surface.toArgb()
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    SampleBottomBar(tab = tab())
                }
            }
        }
    }

    // Home's, then [to]'s once the first frame is drawn, then [then]'s 100 ms after, if any.
    @Composable
    private fun changingTab(to: MainTab, then: MainTab? = null): MainTab {
        var tab by remember { mutableStateOf(MainTab.HOME) }
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it }
            tab = to
            if (then != null) {
                var now = start
                while (now - start < MidwayNanos) now = withFrameNanos { it }
                tab = then
            }
        }
        return tab
    }

    // The tabs' icons' middles, in dp, start to end: in the island's row, before the +, the runs of
    // columns with ink taller than a name's letters.
    private fun BufferedImage.icons(): List<Double> {
        val top = height - px(IslandMargin + BarHeight - Inset)
        val runs = inkRuns(
            xs = px(BlockMargin + Inset) until width - px(BlockMargin + Inset + PlusSize + Inset),
            ys = top until top + px(PlusSize),
            background = surface,
            join = px(JoinGap),
            tallerThan = px(LettersHeight),
        )
        return runs.map { it.center / PxPerDp }
    }

    private fun BufferedImage.bar(): IntArray {
        val top = height - px(IslandMargin + BarHeight)
        return getRGB(0, top, width, height - top, null, 0, width)
    }

    private fun px(dp: Int) = (dp * PxPerDp).toInt()
}

// 20 ms a frame, over most of a second; the third tab chosen 100 ms after the second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 700L
private const val MidwayNanos = 100_000_000L
private const val ChangeMillis = 200

// In dp: the blocks' margin, the island's from the bottom, its height, what's inside it 8 dp in,
// the +.
private const val BlockMargin = 16
private const val IslandMargin = 8
private const val BarHeight = 80
private const val Inset = 8
private const val PlusSize = 64

// A name's letters are under 10 dp tall, an icon's drawing over 16 dp: runs of ink taller than 12
// dp are icons. A drawing's columns all have ink; an icon is over a dp from its name's first letter.
private const val LettersHeight = 12
private const val JoinGap = 1

// In a frame, at most 0.273 of an icon's way; Accounts', the furthest, goes about 36 dp, so 9.8 dp
// and a dp. It must go further than a rounding.
private const val SteepestStep = 0.2735
private const val MaxStep = 10.8
private const val MinTravel = 20.0

// Accounts' icon, 21 dp across and popping a fifth bigger, stays within 14 dp of its middle; its
// name starts 16 dp from it.
private const val PopHalfWidth = 14.0
