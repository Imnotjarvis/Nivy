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
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.Breakdown
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.time.LocalDateTime

/**
 * The other split picked, the panel changes by a fade through, the total staying; another month, the
 * total and the panel do, sliding the way time goes: a later month comes in from the end, an earlier one
 * from the start, the toggle staying, unless one of the two has nothing to split. What changes within a
 * month changes where it is. What's left from another month, which the state says isn't whole, is
 * replaced at once.
 * Measured on frames 20 ms apart, the state changing once the first frame is drawn, on a day none of
 * the months is in, so that the × stays in the month's bar.
 */
class PieChartChangeTest {
    private val frames = mutableListOf<BufferedImage>()
    private var page = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `another split fades through, the total staying`() {
        // given
        val new = PieChartSample.State.copy(breakdown = Breakdown.Accounts)
        val rest = atRest(new)

        // when
        animate(to = new)

        // then
        val old = frames.first()
        val change = frames.indexOfFirst { !it.same(old, old.panelTop()) }
        assertTrue("the panel changes", change > 0)
        val fading = frames.after(change, 40)
        val panelInk = fading.ink(old.panelTop()) / old.ink(old.panelTop())
        assertTrue("40 ms in, the panel is fading: %.2f".format(panelInk), panelInk in Partly)
        assertTrue("40 ms in, the total is as it was", fading.same(old, old.aboveToggle()))
        val done = frames.after(change, 360)
        assertTrue("360 ms in, the new split is drawn as at rest", done.same(rest, 0 until rest.height))
    }

    @Test
    fun `a later month fades through from the end`() {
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

        // then
        val start = changing(rest)
        val atRest = rest.panelStart()
        assertTrue("100 ms in, the panel lies toward the end: $start px, $atRest px at rest", start > atRest)
    }

    @Test
    fun `an earlier month comes from the start`() {
        // given
        val new = PieChartSample.State.copy(
            period = October,
            contentPeriod = October,
            totalAmount = 1_120.0,
            categoryAmounts = Earlier,
        )
        val rest = atRest(new)

        // when
        animate(to = new)

        // then
        val start = changing(rest)
        val atRest = rest.panelStart()
        assertTrue("100 ms in, the panel lies toward the start: $start px, $atRest px at rest", start < atRest)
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
    fun `next to a month with nothing, the toggle fades with the panel`() {
        // given
        val new = PieChartSample.NothingSpent.copy(period = December, contentPeriod = December)
        val rest = atRest(new)

        // when
        animate(to = new)

        // then
        val old = frames.first()
        val toggle = old.blocks()[0]
        val change = frames.indexOfFirst { !it.same(old, toggle) }
        assertTrue("the toggle changes", change > 0)
        val fading = frames.after(change, 40).ink(toggle) / old.ink(toggle)
        assertTrue("40 ms in, the toggle is fading: %.2f".format(fading), fading in Partly)
        val done = frames.after(change, 360)
        assertTrue("360 ms in, the month with nothing is drawn as at rest", done.same(rest, 0 until rest.height))
    }

    @Test
    fun `next to a month with nothing, the toggle leaves on the split it had`() {
        // given: split by account, which a month with nothing isn't
        val new = PieChartSample.NothingSpent.copy(period = December, contentPeriod = December)

        // when
        animate(from = PieChartSample.State.copy(breakdown = Breakdown.Accounts), to = new)

        // then: the half beside the chosen one never takes its fill, which would slide in from there
        val old = frames.first()
        val toggle = old.blocks()[0]
        val beside = old.width / 2 - px(BesideMiddle)
        val change = frames.indexOfFirst { !it.same(old, toggle) }
        val track = colorDistance(old.getRGB(beside, toggle.middle()), page)
        val most = (change until change + LeavingFrames)
            .maxOf { colorDistance(frames[it].getRGB(beside, toggle.middle()), page) }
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

    // What a month change has in common, checked against [rest]: the total fades out, the new month
    // comes in to its place. Returns where the panel starts 100 ms in, on the row at the middle of its top.
    private fun changing(rest: BufferedImage): Int {
        val old = frames.first()
        val total = old.aboveToggle().filter { y -> !old.same(rest, y..y) }
        val change = frames.indexOfFirst { frame -> total.any { y -> !frame.same(old, y..y) } }
        assertTrue("the total changes", change > 0)
        val fading = frames.after(change, 40).ink(total) / old.ink(total)
        assertTrue("40 ms in, the total is fading: %.2f".format(fading), fading in Partly)
        val arriving = frames.after(change, 100)
        val coming = arriving.ink(rest.panelTop()) / rest.ink(rest.panelTop())
        assertTrue("100 ms in, the panel is coming in: %.2f".format(coming), coming in Partly)
        assertTrue("100 ms in, the toggle is as it was", arriving.same(old, old.blocks()[0]))
        val done = frames.after(change, 360)
        assertTrue("360 ms in, the new month is drawn as at rest", done.same(rest, 0 until rest.height))
        return arriving.panelStart(row = rest.panelTop().middle())
    }

    // [from], then [to], once the first frame is drawn.
    private fun animate(from: PieChartStatisticState = PieChartSample.State, to: PieChartStatisticState) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            PieChart {
                var state by remember { mutableStateOf(from) }
                LaunchedEffect(Unit) {
                    withFrameNanos {}
                    state = to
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

    // The panel's top, as tall as a row.
    private fun BufferedImage.panelTop(): IntRange = blocks()[1].let { it.first until it.first + px(TopHeight) }

    // Where the panel starts on [row], the middle of its top at rest: the first pixel
    // from the screen's start that isn't the page's.
    private fun BufferedImage.panelStart(row: Int = panelTop().middle()): Int =
        (0 until width).first { x -> getRGB(x, row) != page }

    // The most ink among [rows]: the color furthest from the page's.
    private fun BufferedImage.ink(rows: Iterable<Int>): Double =
        rows.maxOf { y -> (0 until width).maxOf { x -> colorDistance(getRGB(x, y), page) } }.toDouble()

    // Whether this frame's [rows] are [other]'s, pixel for pixel.
    private fun BufferedImage.same(other: BufferedImage, rows: IntRange): Boolean {
        val height = rows.last - rows.first + 1
        return getRGB(0, rows.first, width, height, null, 0, width)
            .contentEquals(other.getRGB(0, rows.first, width, height, null, 0, width))
    }

    // The frame [millis] after the one at [index].
    private fun List<BufferedImage>.after(index: Int, millis: Int) =
        this[(index - 1 + millis / FrameMillis).coerceAtMost(lastIndex)]

    private fun IntRange.middle() = (first + last) / 2

    private fun px(dp: Double) = (dp * PxPerDp).toInt()
}

// A day of 2024: none of the months the tests show is this month.
private val Elsewhen = FixedTimeProvider(LocalDateTime.of(2024, 1, 24, 12, 0))

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 800L

// The months either side of the sample's, with other amounts.
private val December = TimePeriod(month = Month.fromMonthValue(12), year = 2026)
private val October = TimePeriod(month = Month.fromMonthValue(10), year = 2026)
private val Later = persistentListOf(
    CategoryAmount(category = PieChartSample.Groceries, amount = 610.0),
    CategoryAmount(category = PieChartSample.EatingOut, amount = 450.0),
    CategoryAmount(category = PieChartSample.Transport, amount = 290.0),
    CategoryAmount(category = PieChartSample.Bills, amount = 130.0),
)
private val Earlier = persistentListOf(
    CategoryAmount(category = PieChartSample.Groceries, amount = 480.0),
    CategoryAmount(category = PieChartSample.EatingOut, amount = 320.0),
    CategoryAmount(category = PieChartSample.Transport, amount = 200.0),
    CategoryAmount(category = PieChartSample.Bills, amount = 120.0),
)

// Where the header ends, in dp, and where the month's bar under it does; how far in from the screen's
// start to look for the toggle and the panel, which start 16 dp in, the page's text 24 dp in, and
// how tall a run of rows they are at least, the bar's outline less.
private const val HeaderBottom = 68.0
private const val BarBottom = HeaderBottom + 48.0
private const val BlockInset = 20.0
private const val MinBlock = 24.0

// How far from the screen's middle, where the toggle's halves meet, to look at the half beside the chosen
// one, and the frames it leaves over.
private const val BesideMiddle = 12.0
private const val LeavingFrames = 3

// How much of the panel's top to look at.
private const val TopHeight = 48.0

// How much of the ink counts as part of it.
private val Partly = 0.05..0.95
