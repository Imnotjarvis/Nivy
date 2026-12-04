package com.nivy.loans

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.nivy.base.model.LoanType
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Green
import com.nivy.loans.loan.LoanScreenState
import com.nivy.loans.loan.LoanTab
import com.nivy.loans.loan.UI
import com.nivy.loans.loan.data.DisplayLoan
import com.nivy.loans.loan.sampleLoanScreenState
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewLoan
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * Another tab picked, the Loans screen changes its list by a fade through, sliding the way the tabs
 * lie: Completed comes in from the end, Pending from the start, and an empty tab's message comes in
 * as a list does. A loan added to the tab shown changes where it is. Measured on frames 20 ms apart,
 * the state changing once the first frame is drawn.
 */
class LoansTabChangeTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `Completed comes in from the end`() {
        // given
        val rest = atRest(Completed)

        // when
        animate(to = Completed)

        // then
        val (start, atRest) = changing(rest)
        assertTrue("160 ms in, the new list lies toward the end: $start px, $atRest px at rest", start > atRest)
    }

    @Test
    fun `Pending comes back from the start`() {
        // given
        val rest = atRest(Pending)

        // when
        animate(from = Completed, to = Pending)

        // then
        val (start, atRest) = changing(rest)
        assertTrue("160 ms in, the new list lies toward the start: $start px, $atRest px at rest", start < atRest)
    }

    @Test
    fun `an empty tab's message fades in the same way`() {
        // given
        val pending = Pending.copy(completedLoans = persistentListOf())
        val empty = pending.copy(selectedTab = LoanTab.COMPLETED)
        val rest = atRest(empty)

        // when
        animate(from = pending, to = empty)

        // then
        val (start, atRest) = changing(rest)
        assertTrue("160 ms in, the message lies toward the end: $start px, $atRest px at rest", start > atRest)
    }

    @Test
    fun `a loan added shows where it is`() {
        // given
        val new = Pending.copy(pendingLoans = (Pending.pendingLoans + Car).toImmutableList())
        val rest = atRest(new)

        // when
        animate(to = new)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the list changes", change > 0)
        assertTrue("the frame it changes in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
    }

    // What a tab change has in common, checked against [rest]: the list shown fades out and the new
    // tab's comes in to its place. Returns where the first rows the new tab draws in start on their
    // middle row, 160 ms in and at rest.
    private fun changing(rest: BufferedImage): Pair<Int, Int> {
        val old = frames.first()
        val page = rest.getRGB(0, 0)
        val parts = (0 until rest.height).filter { y -> !old.same(rest, y..y) }.runs()
        // The first rows that change where the old tab draws, and where the new one does: the same
        // rows when both have loans.
        val leaving = parts.first { old.ink(it, page) > 0 }
        val coming = parts.first { rest.ink(it, page) > 0 }
        val change = frames.indexOfFirst { !it.same(old, leaving) }
        assertTrue("the list changes", change > 0)
        val fading = frames.after(change, 40).ink(leaving, page) / old.ink(leaving, page)
        assertTrue("40 ms in, the old tab's list is fading: %.2f".format(fading), fading in Partly)
        val arriving = frames.after(change, 160)
        val arrived = arriving.ink(coming, page) / rest.ink(coming, page)
        assertTrue("160 ms in, the new tab's list is coming in: %.2f".format(arrived), arrived in Partly)
        val done = frames.after(change, 360)
        assertTrue("360 ms in, the new tab is drawn as at rest", done.same(rest, 0 until rest.height))
        val middle = (coming.first + coming.last) / 2
        return arriving.start(middle, page) to rest.start(middle, page)
    }

    // [from], then [to], once the first frame is drawn.
    private fun animate(from: LoanScreenState = Pending, to: LoanScreenState) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            Page {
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
    private fun atRest(state: LoanScreenState): BufferedImage {
        paparazzi.snapshot { Page { state } }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    @Composable
    private fun Page(state: @Composable () -> LoanScreenState) {
        NivyPreview(theme = Theme.LIGHT) {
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

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 800L

// A loan borrowed, paid off: drawn unlike the sample's, wherever it's put.
private val Car = DisplayLoan(
    loan = previewLoan(name = "Car", amount = 12000.0, color = Green, type = LoanType.BORROW),
    loanTotalAmount = 12000.0,
    amountPaid = 12000.0,
    percentPaid = 1.0,
    paidOff = true,
)

// The screenshots' state, the car paid off in the Completed tab, with the Pending tab shown and with
// the Completed tab shown.
private val Pending = sampleLoanScreenState().copy(completedLoans = persistentListOf(Car))
private val Completed = Pending.copy(selectedTab = LoanTab.COMPLETED)

// How much of the ink counts as part of it.
private val Partly = 0.05..0.95
