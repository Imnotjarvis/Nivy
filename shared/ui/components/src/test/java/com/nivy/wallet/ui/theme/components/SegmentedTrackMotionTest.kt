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
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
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
 * Picking another option of a [SegmentedTrack] glides its fill there in under 300 ms, each label in the
 * color that reads on the fill where the fill is, and only there. One picked on the way turns the fill
 * there without a stop. Measured on frames 20 ms apart, along the row through the track's middle, a
 * track of four options with the second picked as the frames start.
 */
class SegmentedTrackMotionTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `the fill glides to the option picked`() {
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
    fun `a label is colored by the fill under it`() {
        // when
        drawChangingTrack()

        // then
        val offFill = frames.first().getRGB(Second.first + px(AtEdge), frames.first().height / 2) to Gray.toArgb()
        val onFill = Nivy.toArgb() to readableTint(Nivy, White).toArgb()
        val crossing = frames.filter { it.fill().first in First.first + 1 until Second.first }
        assertTrue("the fill is seen on its way", crossing.size > 3)
        crossing.forEachIndexed { i, frame ->
            val fill = frame.fill()
            listOf(First, Second).forEach { option ->
                labelOf(option).forEach { x ->
                    val (behind, ink) = when (x) {
                        in fill.first + Smooth..fill.last - Smooth -> onFill
                        !in fill.first - Smooth..fill.last + Smooth -> offFill
                        else -> return@forEach
                    }
                    labelRows(frame).forEach { y ->
                        val pixel = frame.getRGB(x, y)
                        assertTrue(
                            "frame $i, ${pixel.hex()} at $x, $y is between ${behind.hex()} and ${ink.hex()}",
                            pixel.isBetween(behind, ink),
                        )
                    }
                }
            }
        }
        listOf("picked" to Second, "left" to First).forEach { (name, option) ->
            val (start, end) = frames.first().ink(option) to frames.last().ink(option)
            assertTrue("the label $name changes color", colorDistance(start, end) > Clear)
        }
    }

    @Test
    fun `an option picked on the way turns the fill without a stop`() {
        // when: the last one, 100 ms after the second
        drawChangingTrack(then = 3)

        // then
        val starts = frames.map { it.fill().first }
        val change = starts.indexOfFirst { it != starts.first() }
        val steps = starts.drop(change - 1).zipWithNext { before, after -> after - before }
        val turn = OvertakenMillis / FrameMillis
        val slowest = steps.subList(turn - 1, turn + 2).min()
        assertTrue("it never goes back: $steps", steps.all { it >= 0 })
        assertTrue("it doesn't stop as it turns: $steps", slowest >= steps[turn - 2] / 2)
        assertEquals("it ends on the last option", option(3), frames.last().fill())
    }

    @Test
    fun `the fill keeps its corners' curve on its way`() {
        // when
        drawChangingTrack()

        // then
        val rest = frames.first().corners()
        val crossing = frames.filter { it.fill().first in First.first + 1 until Second.first }
        assertTrue("the fill is seen on its way", crossing.size > 3)
        assertTrue("its corners bend: $rest", rest.first() < rest.last() - px(NestedRadius))
        crossing.forEachIndexed { i, frame ->
            val corners = frame.corners()
            assertTrue(
                "frame $i, its rows from the top down are as wide as at rest: $corners, at rest $rest",
                corners.zip(rest).all { (moving, still) -> abs(moving - still) <= 2 },
            )
        }
    }

    // Four options across the screen, 16 dp from its sides, in its middle: the first selected, then
    // the second once the first frame is drawn, and [then] another, 100 ms after.
    private fun drawChangingTrack(then: Int = 1) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            NivyPreview(theme = Theme.LIGHT) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SegmentedTrack(
                        labels = listOf("3M", "6M", "1Y", "All"),
                        selected = changingSelection(then),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) {}
                }
            }
        }
    }

    @Composable
    private fun changingSelection(then: Int): Int {
        var selected by remember { mutableIntStateOf(0) }
        LaunchedEffect(Unit) {
            withFrameNanos {}
            selected = 1
            repeat(OvertakenMillis / FrameMillis) { withFrameNanos {} }
            selected = then
        }
        return selected
    }

    // The frame [millis] after the one at [index].
    private fun List<BufferedImage>.after(index: Int, millis: Int) =
        this[(index - 1 + millis / FrameMillis).coerceAtMost(lastIndex)]

    // Where the fill is along a row of it over the labels, clear of its corners: its first pixel to its last.
    private fun BufferedImage.fill(): IntRange {
        val y = height / 2 - px(OverLabel)
        val xs = (0 until width).filter { colorDistance(getRGB(it, y), Nivy.toArgb()) < Clear }
        return xs.first()..xs.last()
    }

    // How wide the fill is on each of its rows, from its top to where its label starts.
    private fun BufferedImage.corners(): List<Int> {
        val label = height / 2 - px(OverLabel)
        val center = fill().let { (it.first + it.last) / 2 }
        fun filled(x: Int, y: Int) = colorDistance(getRGB(x, y), Nivy.toArgb()) < Clear
        val top = (label downTo 0).first { y -> !filled(center, y) } + 1
        return (top..label).map { y -> (0 until width).count { x -> filled(x, y) } }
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

    // Where an option's label is, by its columns and its rows.
    private fun labelOf(option: IntRange): IntRange =
        ((option.first + option.last) / 2).let { it - px(LabelHalfWidth)..it + px(LabelHalfWidth) }

    private fun labelRows(frame: BufferedImage): IntRange =
        frame.height / 2 - px(LabelHalfHeight)..frame.height / 2 + px(LabelHalfHeight)

    // Whether this is a mix of the two colors, but for rounding.
    private fun Int.isBetween(one: Int, other: Int): Boolean = listOf(16, 8, 0).all { shift ->
        val ends = listOf(one shr shift and 0xFF, other shr shift and 0xFF)
        (this shr shift and 0xFF) in ends.min() - Rounding..ends.max() + Rounding
    }

    private fun Int.hex() = "#%06X".format(this and 0xFFFFFF)

    private fun px(dp: Double) = (dp * PxPerDp).toInt()
}

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 800L

// How long after an option is picked another is, before the fill is there.
private const val OvertakenMillis = 100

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
private const val OverLabel = 9.0

// The radius of the fill's corners, in dp: the track's 16 less the 8 it keeps around its options.
private const val NestedRadius = 8.0

// Just inside an option, in dp, clear of its label; how wide the fill's smoothed edge is at the most, in
// pixels, its corners' curve included; and how far a mix of two colors can be off, in a channel's levels.
private const val AtEdge = 2.0
private const val Smooth = 24
private const val Rounding = 3
