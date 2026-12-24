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
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.assertTurnsInPlace
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.firstChange
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * Another range picked, the simulator keeps what it shows under the range's selector whole while
 * the state's projection is still the old range's, until the new range's is worked out; then it
 * turns into the new range's where it is, the items with it. What's the same in both never changes
 * on the way. Another projection of the same range and the first projection show at once. As the page
 * opens, only its title shows, then all of it at once. Measured on frames 20 ms apart, the state
 * changing once the first frame is drawn, the page scrolled down to where the items meet the month by
 * month panel.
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
    fun `a longer range's projection takes the place of the one shown`() = turnsInPlace(from = Year, to = Five)

    @Test
    fun `a shorter range's projection takes the place of the one shown`() = turnsInPlace(from = Five, to = Year)

    @Test
    fun `so do those further down the page`() {
        turnsInPlace(from = Year, to = Five, scrolled = Savings)
        turnsInPlace(from = Five, to = Year, scrolled = Savings)
    }

    @Test
    fun `the money pressure and a usual month do too`() {
        // given: five years ahead without the fuel, as the sample's usual month is the same over any range
        val new = Five.copy(projection = SimulatorSample.state(SimulatorRange.FiveYears, WithoutFuel).projection)

        // then: under the range's selector, whose fill glides
        turnsInPlace(from = Year, to = new, scrolled = 0, under = SelectorBottom)
    }

    @Test
    fun `the items do too, as what's over them says more over one range than over the other`() {
        // given: savings that run out in the second year, which only two years ahead say
        val items = SimulatorSample.Items + SimulatorSample.Rent
        val year = SimulatorSample.state(items = items)
        val two = SimulatorSample.state(items = items, range = SimulatorRange.TwoYears)

        // then
        turnsInPlace(from = year, to = two, scrolled = 0, under = SelectorBottom)
        turnsInPlace(from = two, to = year, scrolled = 0, under = SelectorBottom)
        turnsInPlace(from = year, to = two)
        turnsInPlace(from = two, to = year)
    }

    @Test
    fun `a switch still moving as another range's projection comes ends where it was flipped to`() {
        // given
        val flipped = Year.copy(items = SimulatorSample.state(items = WithoutFuel).items)
        val new = SimulatorSample.state(items = WithoutFuel, range = SimulatorRange.TwoYears)
        val rest = atRest(new)

        // when: 60 ms after the flip
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            Page(Scrolled) {
                var state by remember { mutableStateOf(Year) }
                LaunchedEffect(Unit) {
                    withFrameNanos {}
                    state = flipped
                    repeat(FlippingFrames) { withFrameNanos {} }
                    state = new
                }
                state
            }
        }

        // then
        assertTrue("it's drawn as at rest", frames.last().same(rest, 0 until rest.height))
    }

    @Test
    fun `the same range's projection changes at once`() {
        // given
        // The projection with the fuel switched off, the items as they were: a switch moves as it's
        // flipped, and that isn't part of the change.
        val new = Year.copy(projection = SimulatorSample.state(items = WithoutFuel).projection)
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

    @Test
    fun `as the page opens, only its title shows, then all of it at once`() {
        // given: the simulation and its items, read before the months ahead
        val opening = Year.copy(loaded = false, ahead = null, projection = null, room = null)
        val title = 0 until (TitleBottom * PxPerDp).toInt()
        val rest = atRest(Year, scrolled = 0)

        // when
        animate(from = opening, to = Year, scrolled = 0)

        // then
        val first = frames.first()
        assertTrue("the title is there", !first.blank(title))
        assertTrue("nothing else is", first.blank(title.last + 1 until first.height))
        val change = frames.indexOfFirst { !it.same(first, 0 until it.height) }
        assertTrue("the page comes", change > 0)
        assertTrue("the frame it comes in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
    }

    // From [from] to another range's [to], the page [scrolled] down, in dp: it turns into it where it is, on
    // the rows [under] this many dp of the screen.
    private fun turnsInPlace(
        from: SimulatorState,
        to: SimulatorState,
        scrolled: Int = Scrolled,
        under: Double = 0.0,
    ) {
        // given
        val rest = atRest(to, scrolled)

        // when
        animate(from, to, scrolled)

        // then
        val rows = (under * PxPerDp).toInt() until rest.height
        frames.assertTurnsInPlace(rest, rows)
        val jump = frames[frames.firstChange(rows)].furthest(frames.first(), rows)
        assertTrue("nothing jumps to its new place: a pixel changes by $jump at first", jump < Jump)
        frames.clear()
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

    // How far the pixel of these [rows] furthest from its color in [other] is from it.
    private fun BufferedImage.furthest(other: BufferedImage, rows: IntRange): Int = rows.maxOf { y ->
        (0 until width).maxOf { x -> colorDistance(getRGB(x, y), other.getRGB(x, y)) }
    }

    // Whether there's nothing on these [rows]: they're the page's own color.
    private fun BufferedImage.blank(rows: IntRange): Boolean = rows.all { y ->
        (0 until width).all { x -> getRGB(x, y) == getRGB(0, height - 1) }
    }

    // Whether this frame's [rows] are [other]'s, pixel for pixel.
    private fun BufferedImage.same(other: BufferedImage, rows: IntRange): Boolean {
        val height = rows.last - rows.first + 1
        return getRGB(0, rows.first, width, height, null, 0, width)
            .contentEquals(other.getRGB(0, rows.first, width, height, null, 0, width))
    }
}

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val Duration = 800L

// Not yet what a switch takes to move, in frames.
private const val FlippingFrames = 3

// How far down, in dp, the page is scrolled: the range's selector above, the items' end and the
// month by month panel, or the savings five years ahead, on screen.
private const val Scrolled = 400

// Further down: the month by month panel and the savings under it, or the savings five years ahead and how
// much an expense can cost.
private const val Savings = 1_100

// What a pixel's channels together change by as what's drawn there goes at once: a text's on its panel is
// near three times this.
private const val Jump = 250

// Where the title ends, in dp, and the range's selector, at the page's top.
private const val TitleBottom = 76.0
private const val SelectorBottom = 200.0

// The first car a year ahead, and five years ahead, each range's projection worked out from the
// sample's months.
private val Year = SimulatorSample.state()
private val Five = SimulatorSample.state(range = SimulatorRange.FiveYears)
private val Fuel = SimulatorSample.Items[2]
private val WithoutFuel = SimulatorSample.Items.map { it.copy(on = it.on && it != Fuel) }
