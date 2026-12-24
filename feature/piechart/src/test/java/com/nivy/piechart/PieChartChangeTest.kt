package com.nivy.piechart

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.toArgb
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.assertTurnsInPlace
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.firstChange
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.ui.testing.sameRow
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.Breakdown
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.time.LocalDateTime

/**
 * The other split picked, the panel turns into the other where it is, the total staying; another month, the
 * total and the panel do, the toggle staying, unless one of the two has nothing to split. What's the same
 * in both never changes on the way. What changes within a month changes at once. What's left from another
 * month, which the state says isn't whole, is replaced at once.
 * Measured on frames 20 ms apart, the state changing once the first frame is drawn, on a day none of
 * the months is in, so that the × stays in the month's bar.
 */
class PieChartChangeTest {
    private val frames = mutableListOf<BufferedImage>()
    private var page = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `another split takes the panel's place, the total staying`() {
        // given
        val new = PieChartSample.State.copy(breakdown = Breakdown.Accounts)
        val rest = atRest(new)

        // when
        animate(to = new)

        // then
        val old = frames.first()
        assertTrue("the total stays as it was", frames.firstChange(old.aboveToggle()) < 0)
        frames.assertTurnsInPlace(rest, rows = old.blocks()[1].first until rest.height)
    }

    @Test
    fun `another month takes the place of the one shown`() {
        // given
        val new = PieChartSample.State.copy(
            period = December,
            contentPeriod = December,
            totalAmount = 1_480.0,
            categoryAmounts = Later,
        )
        val rest = atRest(new)

        // when
        animate(to = new)

        // then: under the month's bar, whose name changes at once
        val old = frames.first()
        val toggle = old.blocks()[0]
        assertTrue("the toggle stays as it was", frames.all { it.differing(old, toggle) == 0 })
        frames.assertTurnsInPlace(rest, rows = px(BarBottom) until rest.height)
    }

    @Test
    fun `under a month whose total leaves something out, the toggle turns into itself lower down`() {
        // given: the note of what's left out, under the total
        val november = PieChartSample.State
        val december = november.copy(period = December, contentPeriod = December, leftOut = 10_000.0)
        listOf(november to december, december to november).forEach { (from, to) ->
            val rest = atRest(to)

            // when
            animate(from = from, to = to)

            // then
            assertNotEquals("the toggle has another place", frames.first().blocks()[0], rest.blocks()[0])
            frames.assertTurnsInPlace(rest, rows = px(BarBottom) until rest.height)
            frames.clear()
        }
    }

    @Test
    fun `a month picked as another comes in goes on from there`() {
        // given
        val december = PieChartSample.State.copy(
            period = December,
            contentPeriod = December,
            totalAmount = 1_480.0,
            categoryAmounts = Later,
        )
        val rest = atRest(PieChartSample.State)

        // when: back to the month it was, 100 ms after another is picked
        animate(to = december, then = PieChartSample.State)

        // then
        val old = frames.first()
        val rows = px(BarBottom) until rest.height
        val shown = frames.drop(1).map { it.differing(old, rows) }
        assertTrue("the other month comes in", shown.max() > 0)
        val steps = shown.zipWithNext { before, after -> after - before }
        assertTrue("it never jumps: $shown", steps.all { it < shown.max() / 2 })
        assertTrue("it ends as it was", rows.all { y -> frames.last().sameRow(rest, y) })
    }

    @Test
    fun `an amount changed within the month changes where it is`() {
        // given: an expense edited from the page
        val new = PieChartSample.State.copy(
            totalAmount = 1_340.0,
            categoryAmounts = persistentListOf(
                CategoryAmount(category = PieChartSample.Groceries, amount = 610.0),
                *PieChartSample.State.categoryAmounts.drop(1).toTypedArray(),
            ),
        )
        val rest = atRest(new)

        // when
        animate(to = new)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the content changes", change > 0)
        assertTrue("the frame it changes in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
    }

    @Test
    fun `next to a month with nothing, the toggle goes with the panel`() {
        // given
        val new = PieChartSample.NothingSpent.copy(period = December, contentPeriod = December)
        val rest = atRest(new)

        // when
        animate(to = new)

        // then
        val old = frames.first()
        val toggle = old.blocks()[0]
        val change = frames.firstChange(toggle)
        assertTrue("the toggle changes", change > 0)
        val going = frames.after(change, 80).ink(toggle) / old.ink(toggle)
        assertTrue("80 ms in, the toggle is going: %.2f".format(going), going in Partly)
        val done = frames.after(change, 360)
        assertTrue("360 ms in, the month with nothing is drawn as at rest", done.same(rest, 0 until rest.height))
    }

    @Test
    fun `next to a month with nothing, the toggle leaves on the split it had`() {
        // given: split by account, which a month with nothing isn't
        val new = PieChartSample.NothingSpent.copy(period = December, contentPeriod = December)
        val rest = atRest(new)

        // when
        animate(from = PieChartSample.State.copy(breakdown = Breakdown.Accounts), to = new)

        // then: the half beside the chosen one never takes its fill, which would slide in from there, on a
        // row of the fill where what comes in its place leaves the page
        val old = frames.first()
        val toggle = old.blocks()[0]
        val beside = old.width / 2 - px(BesideMiddle)
        val fill = toggle.first + px(FillInset)..toggle.last - px(FillInset)
        val row = fill.first { y -> rest.getRGB(beside, y) == page }
        val track = colorDistance(old.getRGB(beside, row), page)
        val most = frames.maxOf { colorDistance(it.getRGB(beside, row), page) }
        assertTrue("the half beside stays as light as its track: %d of %d".format(most, track), most <= track)
    }

    @Test
    fun `what's left from another month is replaced at once`() {
        // given
        val left = PieChartSample.State.copy(contentPeriod = null)
        val new = PieChartSample.State.copy(
            period = December,
            contentPeriod = December,
            totalAmount = 1_480.0,
            categoryAmounts = Later,
        )
        val rest = atRest(new)

        // when
        animate(from = left, to = new)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the content changes", change > 0)
        assertTrue("the frame it changes in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
    }

    // [from], then [to], once the first frame is drawn, then [then], 100 ms after.
    private fun animate(
        from: PieChartStatisticState = PieChartSample.State,
        to: PieChartStatisticState,
        then: PieChartStatisticState = to,
    ) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            PieChart {
                var state by remember { mutableStateOf(from) }
                LaunchedEffect(Unit) {
                    withFrameNanos {}
                    state = to
                    repeat(OvertakenMillis / FrameMillis) { withFrameNanos {} }
                    state = then
                }
                state
            }
        }
    }

    // [state] drawn as it rests, the frames taken so far dropped.
    private fun atRest(state: PieChartStatisticState): BufferedImage {
        paparazzi.snapshot { PieChart { state } }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    @Composable
    private fun PieChart(state: @Composable () -> PieChartStatisticState) {
        NivyPreview(theme = Theme.LIGHT, timeProvider = Elsewhen) {
            page = MaterialTheme.colorScheme.background.toArgb()
            UI(state = state())
        }
    }

    // The runs of rows, below the header, with a block drawn where blocks start, the page's text
    // further in: the toggle, then the panel. The month's bar there is only its outline.
    private fun BufferedImage.blocks(): List<IntRange> =
        (px(HeaderBottom) until height).filter { y -> getRGB(px(BlockInset), y) != page }.runs()
            .filter { it.last - it.first >= px(MinBlock) }

    // The rows between the month's bar and the toggle: the title and the total.
    private fun BufferedImage.aboveToggle(): IntRange = px(BarBottom) until blocks().first().first

    // The most ink among [rows]: the color furthest from the page's.
    private fun BufferedImage.ink(rows: Iterable<Int>): Double =
        rows.maxOf { y -> (0 until width).maxOf { x -> colorDistance(getRGB(x, y), page) } }.toDouble()

    // Whether this frame's [rows] are [other]'s, pixel for pixel.
    private fun BufferedImage.same(other: BufferedImage, rows: IntRange): Boolean {
        val height = rows.last - rows.first + 1
        return getRGB(0, rows.first, width, height, null, 0, width)
            .contentEquals(other.getRGB(0, rows.first, width, height, null, 0, width))
    }

    // How far these [rows] are from [other]'s, over the pixels that differ by more than rounding.
    private fun BufferedImage.differing(other: BufferedImage, rows: IntRange): Int = rows.sumOf { y ->
        (0 until width).sumOf { x -> colorDistance(getRGB(x, y), other.getRGB(x, y)).takeIf { it > Rounding } ?: 0 }
    }

    // The frame [millis] after the one at [index].
    private fun List<BufferedImage>.after(index: Int, millis: Int) =
        this[(index - 1 + millis / FrameMillis).coerceAtMost(lastIndex)]

    private fun px(dp: Double) = (dp * PxPerDp).toInt()
}

// A day of 2024: none of the months the tests show is this month.
private val Elsewhen = FixedTimeProvider(LocalDateTime.of(2024, 1, 24, 12, 0))

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 800L

// How long after a month is picked another is, before the first is all in.
private const val OvertakenMillis = 100

// The month after the sample's, with other amounts.
private val December = TimePeriod(month = Month.fromMonthValue(12), year = 2026)
private val Later = persistentListOf(
    CategoryAmount(category = PieChartSample.Groceries, amount = 610.0),
    CategoryAmount(category = PieChartSample.EatingOut, amount = 450.0),
    CategoryAmount(category = PieChartSample.Transport, amount = 290.0),
    CategoryAmount(category = PieChartSample.Bills, amount = 130.0),
)

// Where the header ends, in dp, and where the month's bar under it does; how far in from the screen's
// start to look for the toggle and the panel, which start 16 dp in, the page's text 24 dp in, and
// how tall a run of rows they are at least, the bar's outline less.
private const val HeaderBottom = 68.0
private const val BarBottom = HeaderBottom + 64.0
private const val BlockInset = 20.0
private const val MinBlock = 24.0

// How far from the screen's middle, where the toggle's halves meet, to look at the half beside the chosen
// one, and how far inside the toggle's edges its fill surely is.
private const val BesideMiddle = 12.0
private const val FillInset = 12.0

// How far a color made of two shares can be from them, its channels together.
private const val Rounding = 6

// How much of the ink counts as part of it.
private val Partly = 0.05..0.95
