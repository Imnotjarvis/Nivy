package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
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
import com.nivy.ui.testing.firstChange
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.sameRow
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import kotlin.math.abs

/**
 * Another choice picked, its fill comes in as the one before gives up its own, in 200 ms: a grid's pills
 * where they are, and a chip's as the tick's room opens in one and closes in the other, what's after them
 * gliding aside. The slider's thumb glides to the stop it's put on, and stays as round and as tall.
 * Measured on frames 20 ms apart, along the row through the screen's middle.
 */
class ChoiceMotionTest {
    private val frames = mutableListOf<BufferedImage>()
    private var page = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `a pill's fill comes in as the other's goes`() {
        // when
        val rest = draw { picked ->
            ChoiceGrid(labels = listOf("Jan", "Feb", "Mar"), selected = picked, inRow = 3) {}
        }

        // then: near the pills' starts, clear of their names
        val (left, taken) = listOf(0, 1).map { place -> px(24.0) + place * (width - px(48.0)) / 3 + px(20.0) }
        val change = firstChange()
        val midway = after(change, 100)
        listOf("left" to left, "picked" to taken).forEach { (name, x) ->
            val (start, end) = frames.first().at(x) to rest.at(x)
            assertTrue(
                "100 ms in, the pill $name is between its two colors",
                colorDistance(midway.at(x), start) > Clear && colorDistance(midway.at(x), end) > Clear,
            )
        }
        // The name, some way further in, reads on it all along: the color furthest from the fill's.
        val pill = (width - px(48.0)) / 3 - px(40.0)
        listOf("left" to left, "picked" to taken).forEach { (name, x) ->
            val faintest = frames.minOf { frame -> (x..x + pill).maxOf { colorDistance(frame.at(it), frame.at(x)) } }
            assertTrue("the name of the pill $name never fades into it: $faintest", faintest > Readable)
        }
        assertAtRest(rest, change)
    }

    @Test
    fun `a chip opens the tick's room, and the next glides aside`() {
        // when
        val rest = draw { picked ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf("Bank", "Cash", "Savings").forEachIndexed { place, name ->
                    ChoiceChip(text = name, chosen = place == picked) {}
                }
            }
        }

        // then: the last chip, which isn't picked, is as wide, and where the room given up and taken leave it
        val change = firstChange()
        val ends = frames.map { frame -> (0 until width).last { x -> frame.at(x) != page } }
        val room = px(MostRoom)
        assertTrue("the row's end never jumps: $ends", ends.zipWithNext().all { (a, b) -> abs(b - a) <= room })
        val firsts = frames.map { it.firstChipEnd() }
        assertTrue("the room closes a step at a time: $firsts", firsts.distinct().size > MostSteps / 2)
        val steps = firsts.zipWithNext { before, after -> before - after }
        assertTrue("it never goes back, and never jumps: $firsts", steps.all { it in 0..room })
        assertAtRest(rest, change)
    }

    @Test
    fun `the thumb glides to its stop, as round and as tall`() {
        // when
        val rest = draw { picked ->
            NivySlider(
                name = "Color strength",
                state = "",
                position = picked.toFloat(),
                range = 0f..3f,
                least = "Soft",
                most = "Bold",
                onPosition = {},
                modifier = Modifier.padding(horizontal = 24.dp),
                steps = 2,
            )
        }

        // then
        val thumbs = frames.map { it.thumb() }
        val change = thumbs.indexOfFirst { it != thumbs.first() }
        assertTrue("the thumb moves", change > 0)
        val end = rest.thumb()
        val midway = thumbs[change - 1 + 40 / FrameMillis]
        assertTrue("40 ms in, it's on its way: $midway", midway.first in thumbs.first().first + 1 until end.first)
        assertTrue("it never goes back", thumbs.zipWithNext().all { (a, b) -> b.first >= a.first })
        assertTrue("it's as wide all along", thumbs.all { abs(it.count() - end.count()) <= 2 })
        assertEquals("300 ms in, it's there", end, thumbs[change - 1 + 300 / FrameMillis])
    }

    // [page] with its first choice picked, then its second once the first frame is drawn; and how it rests.
    private fun draw(page: @Composable (picked: Int) -> Unit): BufferedImage {
        paparazzi.snapshot { Page { page(1) } }
        val rest = frames.removeAt(frames.lastIndex).also { frames.clear() }
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            Page {
                var picked by remember { mutableIntStateOf(0) }
                LaunchedEffect(Unit) {
                    withFrameNanos {}
                    picked = 1
                }
                page(picked)
            }
        }
        return rest
    }

    @Composable
    private fun Page(content: @Composable () -> Unit) {
        NivyPreview(theme = Theme.LIGHT) {
            page = MaterialTheme.colorScheme.background.toArgb()
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) { content() }
        }
    }

    private val width get() = frames.first().width

    private fun BufferedImage.at(x: Int): Int = getRGB(x, height / 2)

    private fun firstChange(): Int = frames
        .firstChange(0 until frames.first().height)
        .also { assertTrue("something changes", it > 0) }

    private fun assertAtRest(rest: BufferedImage, change: Int) {
        val done = after(change, 300)
        assertTrue("300 ms in, it's drawn as at rest", (0 until rest.height).all { y -> done.sameRow(rest, y) })
    }

    private fun after(change: Int, millis: Int) =
        frames[(change - 1 + millis / FrameMillis).coerceAtMost(frames.lastIndex)]

    // Where the first chip ends: before the first gap along the chips' tops.
    private fun BufferedImage.firstChipEnd(): Int {
        fun drawn(x: Int, y: Int) = getRGB(x, y) != page
        val top = (0 until height).first { y -> (0 until width).any { x -> drawn(x, y) } } + px(UnderTop)
        return (0 until width).first { x -> drawn(x, top) && (1..px(Gap)).none { drawn(x + it, top) } }
    }

    // Where the thumb is: the columns with the accent some way above the track.
    private fun BufferedImage.thumb(): IntRange {
        fun accent(y: Int) = (0 until width).filter { x -> colorDistance(getRGB(x, y), Nivy.toArgb()) < Clear }
        val top = (0 until height).first { y -> accent(y).isNotEmpty() }
        val xs = accent(top + px(IntoThumb))
        return xs.first()..xs.last()
    }

    private fun px(dp: Double) = (dp * PxPerDp).toInt()
}

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 800L

// A channel's sum away from a color that still counts as it, and over which colors differ.
private const val Clear = 40

// How far a name's color is from the pill's under it at least, its channels together: halfway from black to
// white, black and white are as far as this from it.
private const val Readable = 300

// How far, in dp, a chip's end can go in a frame: a third of the 20 dp its tick's room opens by.
private const val MostRoom = 7.0

// The frames a change of 200 ms takes, the gap to look for between two chips and how far under a chip's top
// to look for it, inside its outline, in dp.
private const val MostSteps = 200 / FrameMillis
private const val Gap = 8.0
private const val UnderTop = 0.5

// How far under its top the thumb is measured, in dp, clear of the track.
private const val IntoThumb = 4.0
