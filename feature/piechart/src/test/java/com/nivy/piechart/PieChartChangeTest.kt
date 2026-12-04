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

/**
 * The other split picked, the ring and the cards change by a fade through, the total staying; another
 * month, the total, the ring and the cards do, sliding the way time goes: a later month comes in
 * from the end, an earlier one from the start. A slice tapped changes where it is. A chart left from
 * another month, which the state says isn't whole, is replaced at once. Measured on frames 20 ms
 * apart, the state changing once the first frame is drawn.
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
        val change = frames.indexOfFirst { !it.same(old, old.firstCard()) }
        assertTrue("the cards change", change > 0)
        val fading = frames.after(change, 40)
        val card = fading.ink(old.firstCard()) / old.ink(old.firstCard())
        assertTrue("40 ms in, the first card is fading: %.2f".format(card), card in Partly)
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
        val atRest = rest.cardStart()
        assertTrue("160 ms in, the first card lies toward the end: $start px, $atRest px at rest", start > atRest)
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
        val atRest = rest.cardStart()
        assertTrue("160 ms in, the first card lies toward the start: $start px, $atRest px at rest", start < atRest)
    }

    @Test
    fun `a slice tapped changes where it is`() {
        // given
        val new = PieChartSample.State.copy(selectedCategory = SelectedCategory(PieChartSample.Groceries))
        val rest = atRest(new)

        // when
        animate(to = new)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the content changes", change > 0)
        assertTrue("the frame it changes in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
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
    // comes in to its place. Returns where the first card starts on its row 160 ms in.
    private fun changing(rest: BufferedImage): Int {
        val old = frames.first()
        val total = old.aboveToggle().filter { y -> !old.same(rest, y..y) }
        val change = frames.indexOfFirst { frame -> total.any { y -> !frame.same(old, y..y) } }
        assertTrue("the total changes", change > 0)
        val fading = frames.after(change, 40).ink(total) / old.ink(total)
        assertTrue("40 ms in, the total is fading: %.2f".format(fading), fading in Partly)
        val arriving = frames.after(change, 160)
        val coming = arriving.ink(rest.firstCard()) / rest.ink(rest.firstCard())
        assertTrue("160 ms in, the first card is coming in: %.2f".format(coming), coming in Partly)
        val done = frames.after(change, 360)
        assertTrue("360 ms in, the new month is drawn as at rest", done.same(rest, 0 until rest.height))
        return arriving.cardStart(row = rest.firstCard().middle())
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
        NivyPreview(theme = Theme.LIGHT, timeProvider = PieChartSample.November9) {
            page = MaterialTheme.colorScheme.background.toArgb()
            UI(state = state())
        }
    }

    // The runs of rows, below the header, with something drawn where the cards start: the toggle,
    // then each card.
    private fun BufferedImage.blocks(): List<IntRange> =
        (px(HeaderBottom) until height).filter { y -> getRGB(px(CardInset), y) != page }.runs()

    // The rows between the header and the toggle: the title and the total.
    private fun BufferedImage.aboveToggle(): IntRange = px(HeaderBottom) until blocks().first().first

    private fun BufferedImage.firstCard(): IntRange = blocks()[1]

    // Where the first card starts on [row], in the middle of its rows at rest: the first pixel from
    // the screen's start that isn't the page's.
    private fun BufferedImage.cardStart(row: Int = firstCard().middle()): Int =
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

// Where the header ends, in dp, and how far in from the screen's start to look for the toggle and
// the cards, which start 16 dp in.
private const val HeaderBottom = 76.0
private const val CardInset = 24.0

// How much of the ink counts as part of it.
private val Partly = 0.05..0.95
