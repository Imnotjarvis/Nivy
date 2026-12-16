package com.nivy.piechart

import androidx.compose.foundation.ExperimentalFoundationApi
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
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.time.LocalDateTime

/**
 * The other split picked, the donut and the rows change by a fade through, the total staying; another
 * month, the total, the donut and the rows do, sliding the way time goes: a later month comes in
 * from the end, an earlier one from the start. A slice tapped changes where it is, "Show all" opening
 * under it. A chart left from another month, which the state says isn't whole, is replaced at once.
 * Measured on frames 20 ms apart, the state changing once the first frame is drawn, on a day none of
 * the months is in, so that "This month" stays under the month's bar.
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
        val change = frames.indexOfFirst { !it.same(old, old.firstRow()) }
        assertTrue("the rows change", change > 0)
        val fading = frames.after(change, 40)
        val rowInk = fading.ink(old.firstRow()) / old.ink(old.firstRow())
        assertTrue("40 ms in, the first row is fading: %.2f".format(rowInk), rowInk in Partly)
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
        val atRest = rest.rowStart()
        assertTrue("100 ms in, the first row lies toward the end: $start px, $atRest px at rest", start > atRest)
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
        val atRest = rest.rowStart()
        assertTrue("100 ms in, the first row lies toward the start: $start px, $atRest px at rest", start < atRest)
    }

    @Test
    fun `a slice tapped changes where it is`() {
        // given
        val new = PieChartSample.State.copy(selectedCategory = SelectedCategory(PieChartSample.Groceries))
        val rest = atRest(new)

        // when
        animate(to = new)

        // then
        val old = frames.first()
        val change = frames.indexOfFirst { !it.same(old, 0 until it.height) }
        assertTrue("the content changes", change > 0)
        // Down to where "Show all" opens, 16 dp under the donut: what's under it moves as it opens.
        val chart = 0 until old.panelTop() - px(ShowAllAbovePanel)
        assertTrue("the frame it changes in is drawn as at rest to the chart's end", frames[change].same(rest, chart))
        val done = frames.after(change, 360)
        assertTrue("360 ms in, the page is drawn as at rest", done.same(rest, 0 until rest.height))
    }

    @Test
    fun `a chart left from another month is replaced at once`() {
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
    // comes in to its place. Returns where the first row's panel starts on its row 100 ms in.
    private fun changing(rest: BufferedImage): Int {
        val old = frames.first()
        val total = old.aboveToggle().filter { y -> !old.same(rest, y..y) }
        val change = frames.indexOfFirst { frame -> total.any { y -> !frame.same(old, y..y) } }
        assertTrue("the total changes", change > 0)
        val fading = frames.after(change, 40).ink(total) / old.ink(total)
        assertTrue("40 ms in, the total is fading: %.2f".format(fading), fading in Partly)
        val arriving = frames.after(change, 100)
        val coming = arriving.ink(rest.firstRow()) / rest.ink(rest.firstRow())
        assertTrue("100 ms in, the first row is coming in: %.2f".format(coming), coming in Partly)
        val done = frames.after(change, 360)
        assertTrue("360 ms in, the new month is drawn as at rest", done.same(rest, 0 until rest.height))
        return arriving.rowStart(row = rest.firstRow().middle())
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

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun PieChart(state: @Composable () -> PieChartStatisticState) {
        NivyPreview(theme = Theme.LIGHT, timeProvider = Elsewhen) {
            page = MaterialTheme.colorScheme.background.toArgb()
            UI(state = state())
        }
    }

    // The runs of rows, below the header, with a block drawn where blocks start, the page's text
    // further in: the toggle, then the rows' panel. The month's bar there is only its outline.
    private fun BufferedImage.blocks(): List<IntRange> =
        (px(HeaderBottom) until height).filter { y -> getRGB(px(BlockInset), y) != page }.runs()
            .filter { it.last - it.first >= px(MinBlock) }

    // The rows between "This month", under the month's bar, and the toggle: the title and the total.
    private fun BufferedImage.aboveToggle(): IntRange = px(ThisMonthBottom) until blocks().first().first

    // The first of the panel's rows.
    private fun BufferedImage.firstRow(): IntRange = blocks()[1].let { it.first until it.first + px(RowHeight) }

    // Where the rows' panel starts across the screen's middle: where blocks are looked for, its corner
    // rounds it off a little lower.
    private fun BufferedImage.panelTop(): Int =
        (blocks()[1].first downTo 1).first { y -> getRGB(width / 2, y - 1) == page }

    // Where the first row's panel starts on [row], in the middle of its rows at rest: the first pixel
    // from the screen's start that isn't the page's.
    private fun BufferedImage.rowStart(row: Int = firstRow().middle()): Int =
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

// Where the header ends, in dp, and where "This month" does, under the month's bar; how far in from
// the screen's start to look for the toggle and the rows' panel, which start 16 dp in, the page's
// text 24 dp in, and how tall a run of rows they are at least, the bar's outline less.
private const val HeaderBottom = 68.0
private const val ThisMonthBottom = HeaderBottom + 48.0 + 48.0
private const val BlockInset = 20.0
private const val MinBlock = 24.0

// A row of the panel, and how far above the panel "Show all" opens.
private const val RowHeight = 48.0
private const val ShowAllAbovePanel = 8.0

// How much of the ink counts as part of it.
private val Partly = 0.05..0.95
