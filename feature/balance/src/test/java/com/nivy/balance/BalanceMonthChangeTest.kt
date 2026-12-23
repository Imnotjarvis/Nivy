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
import com.nivy.ui.testing.assertTurnsInPlace
import com.nivy.ui.testing.firstChange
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
 * Another month picked, the Balance page keeps what it shows of the old one whole while the
 * state says it isn't, until the new month's content is all there; then what belongs to the month,
 * under the active balance, turns into the new month's where it is, later or earlier: what's the
 * same in both, and the active balance, never changes on the way. The same month's content changes
 * at once. Content left from another month, which the state says isn't whole, is replaced at once.
 * Measured on frames 20 ms apart, the state changing once the first frame is drawn, on a day none of
 * the months is in, so that the × stays in the month's bar.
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
    fun `a later month takes the place of the one shown`() = takesTheMonthsPlace(Later)

    @Test
    fun `an earlier month takes its place the same way`() = takesTheMonthsPlace(Earlier)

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

    // November turns into [month] where it is, under the month's bar, whose label changes at once, the
    // active balance's figure staying.
    private fun takesTheMonthsPlace(month: BalanceState) {
        // given
        val label = labelRows(month.period)
        val balance = currentBalanceRows()
        val rest = atRest(month)

        // when
        animate(to = month)

        // then
        assertTrue("the header stays as it was", frames.firstChange(0 until label.first) < 0)
        assertTrue("the active balance stays as it was", frames.firstChange(balance) < 0)
        frames.assertTurnsInPlace(rest, rows = label.last + 1 until rest.height)
    }

    // The rows of the month's label in its bar, found where November's screen and the same screen
    // under [period] differ.
    private fun labelRows(period: TimePeriod = December): IntRange {
        val rows = rowsChangedBy(November.copy(period = period, contentPeriod = period))
        return rows.first()..rows.last()
    }

    // The rows of the active balance's figure: the first that change with it.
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

    // Whether this frame's [rows] are [other]'s, pixel for pixel.
    private fun BufferedImage.same(other: BufferedImage, rows: IntRange): Boolean {
        val height = rows.last - rows.first + 1
        return getRGB(0, rows.first, width, height, null, 0, width)
            .contentEquals(other.getRGB(0, rows.first, width, height, null, 0, width))
    }
}

// A day of 2024: none of the months the tests show is this month.
private val Elsewhen = FixedTimeProvider(LocalDateTime.of(2024, 1, 24, 12, 0))

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val Duration = 800L

// The sample's month, and the months either side of it, each with its own balance after planned
// payments, planned by its own last day, and its title, which names a month that isn't the current
// one. The one before doesn't say how the balance moved since it began, as only the current month
// does, so that what's under that moves up.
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
    detail = November.detail?.copy(today = null, sinceStart = null),
)
