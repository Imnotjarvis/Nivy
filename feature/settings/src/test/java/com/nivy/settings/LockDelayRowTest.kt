package com.nivy.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import com.nivy.base.model.Theme
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * Lock app's "Lock after leaving" row opens and closes in 200 ms as the switch goes on and off: it
 * grows from nothing as it fades in, or shrinks as it fades out, the rows under it following.
 * Measured on frames 20 ms apart, on the screen's left half (the switch moves at its own pace on the
 * right), on Settings' Privacy section and the one under it, switched once the first frame is drawn.
 */
class LockDelayRowTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi(screenHeight = ScreenHeight) { frames += it }

    @Test
    fun `Lock app switched on, the row under it opens and the rest slides down`() {
        // given
        val from = atRest(lockApp = false)
        val rest = atRest(lockApp = true)

        // when
        animate(lockApp = true)

        // then
        moving(from = from, rest = rest, block = rest)
    }

    @Test
    fun `switched off, it closes`() {
        // given
        val from = atRest(lockApp = true)
        val rest = atRest(lockApp = false)

        // when
        animate(lockApp = false)

        // then
        moving(from = from, rest = rest, block = from)
    }

    @Test
    fun `as the settings are read, the row is drawn at once`() {
        // given
        val rest = atRest(lockApp = true)

        // when
        animate(lockApp = true, reading = true)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first()) }
        assertTrue("Settings changes", change > 0)
        assertTrue(
            "from the frame the row comes in, Settings is drawn as at rest",
            frames.drop(change).all { it.same(rest) },
        )
    }

    // What the row coming or going does, checked against [from] and [rest], Settings at rest before and
    // after, and [block], the one of them the row is drawn in: the first frame is drawn as at rest;
    // 80 ms in, the row under it lies between its places, and what shows of the row above it is the row
    // partly faded; 300 ms in, the frame is drawn as at rest.
    private fun moving(from: BufferedImage, rest: BufferedImage, block: BufferedImage) {
        assertTrue("Settings is drawn as at rest as it shows", frames.first().same(from))
        val change = frames.indexOfFirst { !it.same(frames.first()) }
        assertTrue("Settings changes", change > 0)
        val at = frames.after(change, 80)
        val top = (0 until from.height).first { !from.row(it).contentEquals(rest.row(it)) }
        val page = from.getRGB(0, top)
        // What's under the row, drawn at rest where the row isn't, from where the frame 80 ms in
        // draws otherwise.
        val without = if (block === rest) from else rest
        val changed = (0 until at.height).firstOrNull { !at.row(it).contentEquals(without.row(it)) } ?: top
        val under = without.band(without.drawnFrom(changed, page))
        val (old, new) = from.find(under, changed) to rest.find(under, changed)
        val now = at.find(under, changed)
        assertTrue(
            "80 ms in, the row under it lies between its places: $old, $now, $new",
            now in minOf(old, new) + 1 until maxOf(old, new),
        )
        val shown = at.faded(block, changed until now, page)
        assertTrue("80 ms in, the row is drawn partly: %.2f".format(shown), shown in Partly)
        assertTrue("300 ms in, the frame is drawn as at rest", frames.after(change, 300).same(rest))
    }

    // Settings with Lock app the other way, switched to [lockApp] once the first frame is drawn: by a
    // tap or, when [reading], as the settings are read.
    private fun animate(lockApp: Boolean, reading: Boolean = false) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            var locked by remember { mutableStateOf(!lockApp) }
            LaunchedEffect(Unit) {
                withFrameNanos {}
                locked = lockApp
            }
            Settings(locked, loaded = !reading || locked == lockApp)
        }
    }

    // Settings drawn as it rests, the frames taken so far dropped.
    private fun atRest(lockApp: Boolean): BufferedImage {
        paparazzi.snapshot { Settings(lockApp) }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    // Privacy, and Notifications under it, as Settings draws them.
    @Composable
    private fun Settings(lockApp: Boolean, loaded: Boolean = true) {
        NivyPreview(theme = Theme.LIGHT) {
            CompositionLocalProvider(LocalContext provides ActivityStandIn(LocalContext.current)) {
                Column {
                    PrivacySection(
                        state = SampleSettingsState.copy(lockApp = lockApp, loaded = loaded),
                        onEvent = {},
                        onChooseLockDelay = {},
                        onChooseAmountsToHide = {},
                    )
                    NotificationsSection(SampleSettingsState, onEvent = {})
                }
            }
        }
    }

    // The first row from [top] on that draws something on [background].
    private fun BufferedImage.drawnFrom(top: Int, background: Int): Int =
        (top until height).first { y -> row(y).any { it != background } }

    // The rows from [top] on, Band of them.
    private fun BufferedImage.band(top: Int): List<IntArray> = (top until top + Band).map { row(it) }

    // The first row from [top] on where [band] is drawn, or -1: text moved to another row can be drawn
    // a few pixels off.
    private fun BufferedImage.find(band: List<IntArray>, top: Int): Int =
        (top..height - band.size).firstOrNull { y -> misses(band, y) <= Misses } ?: -1

    // How many pixels of [band] this frame draws otherwise from row [y] on, counted up to past Misses.
    private fun BufferedImage.misses(band: List<IntArray>, y: Int): Int {
        var misses = 0
        for (i in band.indices) {
            val drawn = row(y + i)
            misses += drawn.indices.count { drawn[it] != band[i][it] }
            if (misses > Misses) break
        }
        return misses
    }

    // How much of [block] this frame draws on [rows], over [background]: every pixel lies between the
    // two, and of the ones drawn at all, the middle share; NaN when a pixel is something else.
    private fun BufferedImage.faded(block: BufferedImage, rows: IntRange, background: Int): Double {
        val shares = mutableListOf<Double>()
        for (y in rows) {
            val drawn = row(y)
            val full = block.row(y)
            for (x in drawn.indices) {
                val whole = colorDistance(full[x], background)
                val between = colorDistance(drawn[x], background) + colorDistance(drawn[x], full[x])
                if (between > whole + Rounding) return Double.NaN
                val share = colorDistance(drawn[x], background).toDouble() / whole
                if (whole > Strong && share > Faint) shares += share
            }
        }
        return shares.sorted().getOrElse(shares.size / 2) { Double.NaN }
    }

    // The left half of row [y].
    private fun BufferedImage.row(y: Int): IntArray = getRGB(0, y, width / 2, 1, null, 0, width / 2)

    // Whether this frame is [other], pixel for pixel, on its left half.
    private fun BufferedImage.same(other: BufferedImage): Boolean =
        (0 until height).all { row(it).contentEquals(other.row(it)) }

    // The frame [millis] after the one at [index].
    private fun List<BufferedImage>.after(index: Int, millis: Int) =
        this[(index - 1 + millis / FrameMillis).coerceAtMost(lastIndex)]
}

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 600L

// A screen 800 dp tall, in px: both sections show whole.
private const val ScreenHeight = 2800

// How many rows of what's under the row are looked for: enough to take in its text.
private const val Band = 100

// How many of its pixels a band found elsewhere may be drawn otherwise.
private const val Misses = 200

// How far, in the sum of its channels, a color blended over another may lie off the line between them.
private const val Rounding = 6

// How far from the page, in the sum of its channels, a pixel of the row lies to be weighed, and how
// much of it must show to count as drawn: 80 ms into closing, only the top of the row's card shows, a
// grey near the page's.
private const val Strong = 20
private const val Faint = 0.02

// How much of the row counts as partly drawn.
private val Partly = 0.05..0.95
