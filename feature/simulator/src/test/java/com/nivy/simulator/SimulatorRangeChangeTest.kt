package com.nivy.simulator

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.nivy.base.model.Theme
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * Another range picked, the simulator keeps what it shows under the range's selector whole while
 * the state's projection is still the old range's, until the new range's is worked out; then it
 * changes by a fade through, sliding the way the selector's fill went: a longer range comes in from
 * the end, a shorter one from the start. Another projection of the same range changes where it is,
 * and the first projection shows at once. Measured on frames 20 ms apart, the state changing once
 * the first frame is drawn, the page scrolled down to where the items meet the month by month panel.
 */
class SimulatorRangeChangeTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `the page waits for the range's projection`() {
        // given
        val working = Year.copy(range = SimulatorRange.FiveYears)

        // when
        animate(to = working)

        // then
        val old = frames.first()
        val changed = frames.indexOfFirst { !it.same(old, 0 until it.height) }
        assertTrue("under the range's selector, frame $changed isn't the first", changed < 0)
    }

    @Test
    fun `a longer range comes in from the end`() {
        // given
        val rest = atRest(Five)

        // when
        animate(to = Five)

        // then
        val (start, atRest) = changing(rest)
        assertTrue("100 ms in, the new content lies toward the end: $start px, $atRest px at rest", start > atRest)
    }

    @Test
    fun `a shorter range comes from the start`() {
        // given
        val rest = atRest(Year)

        // when
        animate(from = Five, to = Year)

        // then
        val (start, atRest) = changing(rest)
        assertTrue("100 ms in, the new content lies toward the start: $start px, $atRest px at rest", start < atRest)
    }

    @Test
    fun `the same range's projection changes where it is`() {
        // given
        // The projection with the fuel switched off, the items as they were: a switch moves as it's
        // flipped, and that isn't part of the change.
        val withoutFuel = SimulatorSample.state(items = SimulatorSample.Items.map { it.copy(on = it.on && it != Fuel) })
        val new = Year.copy(projection = withoutFuel.projection)
        val rest = atRest(new)

        // when
        animate(to = new)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the content changes", change > 0)
        assertTrue("the frame it changes in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
    }

    @Test
    fun `the first projection shows at once`() {
        // given
        val rest = atRest(Year, scrolled = 0)

        // when
        animate(from = Year.copy(projection = null), to = Year, scrolled = 0)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the projection shows", change > 0)
        assertTrue("the frame it shows in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
    }

    // What a range change has in common, checked against [rest]: the content fades out and the new
    // range's comes in to its place. Returns where the first rows that change start on their middle
    // row, 100 ms in and at rest.
    private fun changing(rest: BufferedImage): Pair<Int, Int> {
        val old = frames.first()
        val page = rest.getRGB(0, rest.height - 1)
        val part = (0 until rest.height).filter { y -> !old.same(rest, y..y) }.runs().first()
        val change = frames.indexOfFirst { !it.same(old, part) }
        assertTrue("the content changes", change > 0)
        val fading = frames.after(change, 40).ink(part, page) / old.ink(part, page)
        assertTrue("40 ms in, the old range's content is fading: %.2f".format(fading), fading in Partly)
        val arriving = frames.after(change, 100)
        val coming = arriving.ink(part, page) / rest.ink(part, page)
        assertTrue("100 ms in, the new range's content is coming in: %.2f".format(coming), coming in Partly)
        val done = frames.after(change, 360)
        assertTrue("360 ms in, the new range is drawn as at rest", done.same(rest, 0 until rest.height))
        val middle = (part.first + part.last) / 2
        return arriving.start(middle, page) to rest.start(middle, page)
    }

    // [from], then [to], once the first frame is drawn, the page [scrolled] down, in dp.
    private fun animate(from: SimulatorState = Year, to: SimulatorState, scrolled: Int = Scrolled) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            Page(scrolled) {
                var state by remember { mutableStateOf(from) }
                LaunchedEffect(Unit) {
                    withFrameNanos {}
                    state = to
                }
                state
            }
        }
    }

    // [state] drawn as it rests, the page [scrolled] down, the frames taken so far dropped.
    private fun atRest(state: SimulatorState, scrolled: Int = Scrolled): BufferedImage {
        paparazzi.snapshot { Page(scrolled) { state } }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    @Composable
    private fun Page(scrolled: Int, state: @Composable () -> SimulatorState) {
        NivyPreview(theme = Theme.LIGHT, timeProvider = SimulatorSample.November9) {
            val offset = with(LocalDensity.current) { scrolled.dp.roundToPx() }
            SimulatorUi(state = state(), onEvent = {}, scrollState = rememberScrollState(offset))
        }
    }

    // The most ink among [rows]: the color furthest from the [page]'s.
    private fun BufferedImage.ink(rows: IntRange, page: Int): Double =
        rows.maxOf { y -> (0 until width).maxOf { x -> colorDistance(getRGB(x, y), page) } }.toDouble()

    // Where something is first drawn on [row], from the screen's start.
    private fun BufferedImage.start(row: Int, page: Int): Int = (0 until width).first { x -> getRGB(x, row) != page }

    // Whether this frame's [rows] are [other]'s, pixel for pixel.
    private fun BufferedImage.same(other: BufferedImage, rows: IntRange): Boolean {
        val height = rows.last - rows.first + 1
        return getRGB(0, rows.first, width, height, null, 0, width)
            .contentEquals(other.getRGB(0, rows.first, width, height, null, 0, width))
    }

    // The frame [millis] after the one at [index].
    private fun List<BufferedImage>.after(index: Int, millis: Int) =
        this[(index - 1 + millis / FrameMillis).coerceAtMost(lastIndex)]
}

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 800L

// How far down, in dp, the page is scrolled: the range's selector above, the items' end and the
// month by month panel, or the savings five years ahead, on screen.
private const val Scrolled = 400

// The first car a year ahead, and five years ahead, each range's projection worked out from the
// sample's months.
private val Year = SimulatorSample.state()
private val Five = SimulatorSample.state(range = SimulatorRange.FiveYears)
private val Fuel = SimulatorSample.Items[2]

// How much of the ink counts as part of it.
private val Partly = 0.05..0.95
