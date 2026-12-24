package com.nivy.wallet.ui.component.transaction

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.design.system.NivyMaterial3Theme
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.DueSection
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import java.util.UUID

/**
 * The list's rows come and go in 200 ms: a row removed fades out where it was, one
 * added or a section opened fades in, and what's under them slides to its new place. Without its
 * animations the list changes at once. Measured on frames 20 ms apart, the list changing once the
 * first frame is drawn.
 */
class TransactionsRowMotionTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi(screenHeight = ScreenHeight) { frames += it }

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `a row removed fades out, the rows under it sliding up`() {
        // given
        val rest = atRest(Fewer)

        // when
        animate(from = Whole, to = Fewer)

        // then
        moving(full = frames.first(), lower = frames.first(), upper = rest, rest = rest)
    }

    @Test
    fun `a section opened brings its rows in, what's under it sliding down`() {
        // given
        val opened = Whole.copy(upcomingExpanded = true)
        val rest = atRest(opened)

        // when
        animate(from = Whole, to = opened)

        // then
        moving(full = rest, lower = rest, upper = frames.first(), rest = rest)
    }

    @Test
    fun `a row added fades in, the rows under it sliding down`() {
        // given
        val rest = atRest(Whole)

        // when
        animate(from = Fewer, to = Whole)

        // then
        moving(full = rest, lower = rest, upper = frames.first(), rest = rest)
    }

    @Test
    fun `without its animations the list changes at once`() {
        // given
        val rest = atRest(Fewer, animated = false)

        // when
        animate(from = Whole, to = Fewer, animated = false)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the list changes", change > 0)
        assertTrue("the frame it changes in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
    }

    // What a row coming or going has in common, checked against [rest]: [full] is the list at rest
    // with the row, [lower] the one where what's under the row lies lower, [upper] the one where it
    // lies higher. 80 ms in, what's under the row lies between its two places, and the row, where
    // that hasn't reached it, is partly drawn; 300 ms in, the list from the row down is drawn as at
    // rest. Above it, a section's arrow turns on its own, at its own pace.
    private fun moving(full: BufferedImage, lower: BufferedImage, upper: BufferedImage, rest: BufferedImage) {
        val page = rest.getRGB(0, rest.height - 1)
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the list changes", change > 0)
        val at = frames.after(change, 80)
        val end = at.lastInk(page)
        assertTrue(
            "80 ms in, what's under the row lies between its places: ${upper.lastInk(page)} < $end < " +
                "${lower.lastInk(page)}",
            end in upper.lastInk(page) + 1 until lower.lastInk(page),
        )
        // The row starts where the two lists first differ down the screen's middle: clear of a
        // section's arrow, and of the rounded corners at the end of the row's panel, which move to the
        // panel's new end at once. What's under the row has left this much of it to it alone.
        val middle = upper.width / 2
        val start = (0 until upper.height).first { y -> upper.getRGB(middle, y) != lower.getRGB(middle, y) }
        val row = start until start + end - upper.lastInk(page)
        val shown = at.ink(row, page) / full.ink(row, page)
        assertTrue("80 ms in, the row is partly drawn: %.2f".format(shown), shown in Partly)
        val done = frames.after(change, 300)
        assertTrue("300 ms in, the list is drawn as at rest", done.same(rest, start until rest.height))
    }

    // [from], then [to], once the first frame is drawn.
    private fun animate(from: ListState, to: ListState, animated: Boolean = true) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            var state by remember { mutableStateOf(from) }
            LaunchedEffect(Unit) {
                withFrameNanos {}
                state = to
            }
            TransactionList(state, animated)
        }
    }

    // [state] drawn as it rests, the frames taken so far dropped.
    private fun atRest(state: ListState, animated: Boolean = true): BufferedImage {
        paparazzi.snapshot { TransactionList(state, animated) }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    // As on Home: room under what's over the list, then payments to come and the history.
    @Composable
    private fun TransactionList(state: ListState, animated: Boolean) {
        NivyMaterial3Theme(dark = false) {
            NivyPreview(theme = Theme.LIGHT, timeProvider = FixedTime) {
                LazyColumn {
                    item { Spacer(Modifier.height(16.dp)) }
                    transactions(
                        baseData = AppBaseData("EUR", persistentListOf(Bank), persistentListOf()),
                        upcoming = DueSection(
                            trns = persistentListOf(Gym),
                            expanded = state.upcomingExpanded,
                            stats = IncomeExpensePair(income = BigDecimal.ZERO, expense = BigDecimal("35")),
                        ),
                        overdue = null,
                        history = state.history,
                        emptyStateTitle = "",
                        emptyStateText = "",
                        shouldShowAccountSpecificColorInTransactions = false,
                        onPayOrGet = {},
                        setUpcomingExpanded = {},
                        setOverdueExpanded = {},
                        motion = if (animated) RowsMotion.Each else RowsMotion.Still,
                    )
                }
            }
        }
    }

    // The most ink among [rows]: the color furthest from the [page]'s.
    private fun BufferedImage.ink(rows: IntRange, page: Int): Double =
        rows.maxOf { y -> (0 until width).maxOf { x -> colorDistance(getRGB(x, y), page) } }.toDouble()

    // The last row anything is drawn on.
    private fun BufferedImage.lastInk(page: Int): Int =
        (height - 1 downTo 0).first { y -> (0 until width).any { x -> getRGB(x, y) != page } }

    // Whether this frame's [rows] are [other]'s, pixel for pixel, on their first [columns].
    private fun BufferedImage.same(other: BufferedImage, rows: IntRange, columns: Int = width): Boolean {
        val height = rows.last - rows.first + 1
        return getRGB(0, rows.first, columns, height, null, 0, columns)
            .contentEquals(other.getRGB(0, rows.first, columns, height, null, 0, columns))
    }

    // The frame [millis] after the one at [index].
    private fun List<BufferedImage>.after(index: Int, millis: Int) =
        this[(index - 1 + millis / FrameMillis).coerceAtMost(lastIndex)]

    // What the list shows: the payments to come, opened or not, and the history.
    private data class ListState(
        val history: ImmutableList<TransactionHistoryItem>,
        val upcomingExpanded: Boolean = false,
    )

    private companion object {
        val Bank = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR", id = UUID(0, 10))

        private fun expense(n: Long, title: String, amount: Double, at: String, settled: Boolean = true) =
            previewTransaction(
                type = TransactionType.EXPENSE,
                account = Bank,
                amount = amount,
                time = Instant.parse(at),
                settled = settled,
                title = title,
                id = UUID(0, n),
            )

        val Gym = expense(1, "Gym", 35.0, "2026-11-10T09:00:00Z", settled = false)
        val Lunch = expense(2, "Lunch", 8.9, "2026-11-06T12:00:00Z")
        val Bus = expense(3, "Bus ticket", 3.5, "2026-11-06T08:00:00Z")
        val Dinner = expense(4, "Dinner out", 42.5, "2026-11-05T20:00:00Z")

        // Two days of history, and the same without the bus ticket: the day's total is left as it is,
        // so only the row changes.
        val Whole = ListState(
            history = persistentListOf(
                TransactionHistoryDateDivider(LocalDate.of(2026, 11, 6), income = 0.0, expenses = 12.4),
                TransactionHistoryEntry(Lunch),
                TransactionHistoryEntry(Bus),
                TransactionHistoryDateDivider(LocalDate.of(2026, 11, 5), income = 0.0, expenses = 42.5),
                TransactionHistoryEntry(Dinner),
            ),
        )
        val Fewer = ListState(
            history = persistentListOf(
                TransactionHistoryDateDivider(LocalDate.of(2026, 11, 6), income = 0.0, expenses = 12.4),
                TransactionHistoryEntry(Lunch),
                TransactionHistoryDateDivider(LocalDate.of(2026, 11, 5), income = 0.0, expenses = 42.5),
                TransactionHistoryEntry(Dinner),
            ),
        )

        /** November 7, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 7, 12, 0))
    }
}

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 600L

// Taller than the phone's screen, in px, so the list opened ends on it.
private const val ScreenHeight = 4_000

// How much of the ink counts as part of it.
private val Partly = 0.05..0.95
