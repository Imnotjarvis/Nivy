package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Nivy
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import kotlin.math.abs

/**
 * Picking another option of a [SegmentedTrack] slides its fill there, and the labels fade to their
 * colors, over a fifth of a second. Measured on frames 20 ms apart, along the row through the
 * track's middle, a track of four options with the second picked as the frames start.
 */
class SegmentedTrackMotionTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `the fill slides to the option picked`() {
        // when
        drawChangingTrack()

        // then
        val before = frames.first().fill()
        assertEquals("before, the fill spans the first option", First, before)
        val change = frames.indexOfFirst { it.fill() != before }
        assertTrue("the fill moves", change > 0)
        val sliding = frames.after(change, 100).fill()
        assertTrue(
            "100 ms in, the fill is between the options: $sliding",
            sliding.first > First.first && sliding.first < Second.first,
        )
        assertTrue(
            "100 ms in, it's as wide as an option: ${sliding.count()} px",
            abs(sliding.count() - First.count()) <= 2,
        )
        val last = frames.last().fill()
        assertEquals("after, the fill spans the second option", Second, last)
        assertEquals("300 ms in, the fill is where it ends", last, frames.after(change, 300).fill())
    }

    @Test
    fun `the labels fade to their colors`() {
        // when
        drawChangingTrack()

        // then
        val change = frames.indexOfFirst { it.ink(Second) != frames.first().ink(Second) }
        assertTrue("the label picked changes", change > 0)
        listOf("picked" to Second, "left" to First).forEach { (name, option) ->
            val start = frames.first().ink(option)
            val end = frames.last().ink(option)
            val fading = frames.after(change, 100).ink(option)
            assertTrue(
                "100 ms in, the label $name is between ${start.hex()} and ${end.hex()}: ${fading.hex()}",
                colorDistance(fading, start) > Clear && colorDistance(fading, end) > Clear,
            )
        }
    }

    // Four options across the screen, 16 dp from its sides, in its middle: the first selected, then
    // the second once the first frame is drawn.
    private fun drawChangingTrack() {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            NivyPreview(theme = Theme.LIGHT) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SegmentedTrack(
                        labels = listOf("3M", "6M", "1Y", "All"),
                        selected = changingSelection(),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) {}
                }
            }
        }
    }

    @Composable
    private fun changingSelection(): Int {
        var selected by remember { mutableIntStateOf(0) }
        LaunchedEffect(Unit) {
            withFrameNanos {}
            selected = 1
        }
        return selected
    }

    // The frame [millis] after the one at [index].
    private fun List<BufferedImage>.after(index: Int, millis: Int) =
        this[(index - 1 + millis / FrameMillis).coerceAtMost(lastIndex)]

    // Where the fill is along the track's middle row: its first pixel to its last.
    private fun BufferedImage.fill(): IntRange {
        val y = height / 2
        val xs = (0 until width).filter { colorDistance(getRGB(it, y), Nivy.toArgb()) < Clear }
        return xs.first()..xs.last()
    }

    // An option's label: the color furthest from what's behind it, over the label's middle, where
    // the fill's ends don't reach 100 ms in. What's behind it shows above the label, inside the fill.
    private fun BufferedImage.ink(option: IntRange): Int {
        val (center, middle) = (option.first + option.last) / 2 to height / 2
        val behind = getRGB(center, middle - px(AboveLabel))
        val xs = center - px(LabelHalfWidth)..center + px(LabelHalfWidth)
        val ys = middle - px(LabelHalfHeight)..middle + px(LabelHalfHeight)
        return xs.flatMap { x -> ys.map { y -> getRGB(x, y) } }.maxBy { colorDistance(it, behind) }
    }

    private fun Int.hex() = "#%06X".format(this and 0xFFFFFF)

    private fun px(dp: Double) = (dp * PxPerDp).toInt()
}

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 800L

// A channel's sum away from a color that still counts as it, and over which colors differ.
private const val Clear = 40

// The options, in pixels across the 1440 px screen: the track 16 dp in from each side, 8 dp
// between its ends and its options and between options, a quarter of what's left each.
private const val Gap = 28
private const val OptionWidth = (1440 - 2 * 56 - 5 * Gap) / 4
private val First = option(0)
private val Second = option(1)

private fun option(index: Int): IntRange {
    val start = 56 + Gap + index * (OptionWidth + Gap)
    return start until start + OptionWidth
}

// A label's middle, in dp from its center, and how far above its center what's behind it shows.
private const val LabelHalfWidth = 12.0
private const val LabelHalfHeight = 8.0
private const val AboveLabel = 15.0
