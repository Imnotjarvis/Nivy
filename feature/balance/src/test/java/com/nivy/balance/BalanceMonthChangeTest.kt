package com.nivy.balance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Another month picked, the net worth screen keeps what it shows of the old one whole while the
 * state says it isn't, until the new month's content is all there; then what belongs to the month,
 * under the current balance, changes by a fade through, sliding the way time goes: a later month
 * comes in from the end, an earlier one from the start. The current balance stays as it is. The
 * same month's content changes where it is. Content left from another month, which the state says
 * isn't whole, is replaced at once. Measured on frames 20 ms apart, the state changing once the
 * first frame is drawn, on a day none of the months is in, so that "This month" stays under the
 * month's bar.
 */
class BalanceMonthChangeTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `the page waits for the month's content`() {
        // given
        val label = labelRows()
        val loading = November.copy(
            period = December,
            contentPeriod = null,
            plannedPaymentsAmount = Later.plannedPaymentsAmount,
            balanceAfterPlannedPayments = Later.balanceAfterPlannedPayments,
            plannedBy = Later.plannedBy,
            detail = null,
        )

        // when
        animate(to = loading)

        // then
        val old = frames.first()
        val below = label.last + 1 until old.height
        val changed = frames.indexOfFirst { !it.same(old, below) }
        assertTrue("below the top bar, frame $changed isn't the first", changed < 0)
    }

    @Test
    fun `a later month fades through from the end`() {
        // given
        val label = labelRows()
        val balance = currentBalanceRows()
        val rest = atRest(Later)

        // when
        animate(to = Later)

        // then
        val (start, atRest) = changing(rest, label, balance)
        assertTrue("100 ms in, the new content lies toward the end: $start px, $atRest px at rest", start > atRest)
    }

    @Test
    fun `an earlier month comes from the start`() {
        // given
        val label = labelRows()
        val balance = currentBalanceRows()
        val rest = atRest(Earlier)

        // when
        animate(to = Earlier)

        // then
        val (start, atRest) = changing(rest, label, balance)
        assertTrue("100 ms in, the new content lies toward the start: $start px, $atRest px at rest", start < atRest)
    }

    @Test
    fun `the same month's content changes where it is`() {
        // given
        val new = November.copy(plannedPaymentsAmount = -512.3, balanceAfterPlannedPayments = 5_788.6)
        val rest = atRest(new)

        // when
        animate(to = new)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the content changes", change > 0)
        assertTrue("the frame it changes in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
    }

    @Test
    fun `another month's content, left from before, is replaced at once`() {
        // given
        val left = November.copy(period = December, contentPeriod = null)
        val rest = atRest(Later)

        // when
        animate(from = left, to = Later)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the content changes", change > 0)
        assertTrue("the frame it changes in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
    }

    // What a month change has in common, checked against [rest], [label] the month's label and
    // [balance] the current balance's figure: the figures fade out, the current balance's staying as
    // it is, and the new month comes in to its place. Returns where the figures start on their
    // middle row, 100 ms in and at rest.
    private fun changing(rest: BufferedImage, label: IntRange, balance: IntRange): Pair<Int, Int> {
        val old = frames.first()
        val page = rest.getRGB(0, rest.height - 1)
        val figures = (label.last + 1 until rest.height).filter { y -> !old.same(rest, y..y) }.runs().first()
        val change = frames.indexOfFirst { !it.same(old, figures) }
        assertTrue("the figures change", change > 0)
        val leaving = frames.after(change, 40)
        val fading = leaving.ink(figures, page) / old.ink(figures, page)
        assertTrue("40 ms in, the figures are fading: %.2f".format(fading), fading in Partly)
        assertTrue("40 ms in, the current balance is as it was", leaving.same(old, balance))
        val arriving = frames.after(change, 100)
        val coming = arriving.ink(figures, page) / rest.ink(figures, page)
        assertTrue("100 ms in, the new figures are coming in: %.2f".format(coming), coming in Partly)
        val done = frames.after(change, 360)
        assertTrue("360 ms in, the new month is drawn as at rest", done.same(rest, 0 until rest.height))
        val middle = (figures.first + figures.last) / 2
        return arriving.start(middle, page) to rest.start(middle, page)
    }

    // The rows of the month's label in its bar, found where November's screen and the same screen
    // under December differ.
    private fun labelRows(): IntRange {
        val rows = rowsChangedBy(November.copy(period = December, contentPeriod = December))
        return rows.first()..rows.last()
    }

    // The rows of the current balance's figure: the first that change with it.
    private fun currentBalanceRows(): IntRange = rowsChangedBy(November.copy(currentBalance = 6_101.25)).runs().first()

    // The rows that differ between November's screen and [state], drawn at rest.
    private fun rowsChangedBy(state: BalanceState): List<Int> {
        val before = atRest(November)
        val after = atRest(state)
        val rows = (0 until before.height).filter { y -> !before.same(after, y..y) }
        assertTrue("something changes", rows.isNotEmpty())
        return rows
    }

    // [from], then [to], once the first frame is drawn.
    private fun animate(from: BalanceState = November, to: BalanceState) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            Screen {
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
    private fun atRest(state: BalanceState): BufferedImage {
        paparazzi.snapshot { Screen { state } }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    @Composable
    private fun Screen(state: @Composable () -> BalanceState) {
        NivyPreview(theme = Theme.LIGHT, timeProvider = Elsewhen) {
            UI(state = state())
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

// A day of 2024: none of the months the tests show is this month.
private val Elsewhen = FixedTimeProvider(LocalDateTime.of(2024, 1, 24, 12, 0))

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 800L

// The sample's month, and the months either side of it, each with its own balance after planned
// payments, planned by its own last day, and its title, which names a month that isn't the current
// one.
private val November = BalanceSample.State
private val Later = November.copy(
    period = TimePeriod(month = Month.fromMonthValue(12), year = 2026),
    contentPeriod = TimePeriod(month = Month.fromMonthValue(12), year = 2026),
    plannedPaymentsAmount = -1_412.8,
    balanceAfterPlannedPayments = 4_887.9,
    plannedBy = LocalDate.of(2026, 12, 31),
    detail = November.detail?.copy(today = null),
)
private val December = Later.period
private val Earlier = November.copy(
    period = TimePeriod(month = Month.fromMonthValue(10), year = 2026),
    contentPeriod = TimePeriod(month = Month.fromMonthValue(10), year = 2026),
    plannedPaymentsAmount = 0.0,
    balanceAfterPlannedPayments = 6_300.7,
    plannedBy = LocalDate.of(2026, 10, 31),
    detail = November.detail?.copy(today = null),
)

// How much of the ink counts as part of it.
private val Partly = 0.05..0.95
