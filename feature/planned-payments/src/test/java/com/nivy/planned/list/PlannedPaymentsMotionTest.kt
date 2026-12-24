package com.nivy.planned.list

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nivy.base.model.IntervalType
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.CategoryId
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewPlannedPaymentRule
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.time.Instant
import java.time.LocalDateTime
import java.util.Locale
import java.util.UUID

/**
 * The planned payments come and go in 200 ms: a section closed or a payment deleted
 * fades out where it was, and what's under it slides up to its new place. Measured on frames 20 ms
 * apart, the list changing once the first frame is drawn.
 */
class PlannedPaymentsMotionTest {
    private val frames = mutableListOf<BufferedImage>()
    private var page = 0

    @get:Rule
    val paparazzi = measuringPaparazzi(screenHeight = ScreenHeight) { frames += it }

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `a section closed, its rows fade out and what's under it slides up`() {
        // given
        val closed = Whole.copy(oneTimeExpanded = false)
        val full = atRest(Whole)
        val rest = atRest(closed)

        // when
        animate(from = Whole, to = closed)

        // then
        moving(full = full, rest = rest)
    }

    @Test
    fun `a payment deleted fades out`() {
        // given
        val fewer = Whole.copy(recurring = listOf(Rent, Salary))
        val full = atRest(Whole)
        val rest = atRest(fewer)

        // when
        animate(from = Whole, to = fewer)

        // then
        moving(full = full, rest = rest)
    }

    // What a row going has in common, checked against [rest], [full] the list at rest with the row:
    // the first frame is drawn as [full], nothing fading in as the list shows; 80 ms in, what's under
    // the row lies between its two places, and the row, where that hasn't reached it, is partly drawn;
    // 300 ms in, the list from the row down is drawn as at rest. Above it, a section's arrow turns on
    // its own, at its own pace.
    private fun moving(full: BufferedImage, rest: BufferedImage) {
        assertTrue("the list is drawn as at rest as it shows", frames.first().same(full, 0 until full.height))
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the list changes", change > 0)
        val at = frames.after(change, 80)
        val end = at.lastInk()
        assertTrue(
            "80 ms in, what's under the row lies between its places: ${rest.lastInk()} < $end < ${full.lastInk()}",
            end in rest.lastInk() + 1 until full.lastInk(),
        )
        // The two lists first differ, on their start's half, where what's over the row takes its corners
        // or gives them up; past those corners, where the row starts. What's under it has left this much
        // of it to it alone.
        val half = rest.width / 2
        val start = (0 until rest.height).first { y -> !rest.same(full, y..y, 0 until half) }
        val top = (start until rest.height).first { y -> !rest.same(full, y..y, PastCorners until half) }
        val row = top until top + end - rest.lastInk()
        val shown = at.ink(row) / full.ink(row)
        assertTrue("80 ms in, the row is partly drawn: %.2f".format(shown), shown in Partly)
        val done = frames.after(change, 300)
        assertTrue("300 ms in, the list is drawn as at rest", done.same(rest, start until rest.height))
    }

    // [from], then [to], once the first frame is drawn.
    private fun animate(from: ListState, to: ListState) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            var state by remember { mutableStateOf(from) }
            LaunchedEffect(Unit) {
                withFrameNanos {}
                state = to
            }
            PlannedList(state)
        }
    }

    // [state] drawn as it rests, the frames taken so far dropped.
    private fun atRest(state: ListState): BufferedImage {
        paparazzi.snapshot { PlannedList(state) }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    // The list without the screen's bottom bar, so that the list's last row is the last thing drawn.
    @Composable
    private fun PlannedList(state: ListState) {
        NivyPreview(theme = Theme.LIGHT, timeProvider = FixedTime) {
            page = MaterialTheme.colorScheme.background.toArgb()
            PlannedPaymentsLazyColumn(
                header = { Text("Planned payments") },
                currency = "EUR",
                categories = persistentListOf(Housing, Work),
                accounts = persistentListOf(Bank),
                oneTime = persistentListOf(listed(Concert)),
                oneTimeIncome = 0.0,
                oneTimeExpenses = 80.0,
                recurring = state.recurring.map(::listed).toImmutableList(),
                recurringIncome = 2_100.0,
                recurringExpenses = 750.0,
                oneTimeExpanded = state.oneTimeExpanded,
                recurringExpanded = true,
                setOneTimeExpanded = {},
                setRecurringExpanded = {},
            )
        }
    }

    // The most ink among [rows]: the color furthest from the page's.
    private fun BufferedImage.ink(rows: IntRange): Double =
        rows.maxOf { y -> (0 until width).maxOf { x -> colorDistance(getRGB(x, y), page) } }.toDouble()

    // The last row anything is drawn on.
    private fun BufferedImage.lastInk(): Int =
        (height - 1 downTo 0).first { y -> (0 until width).any { x -> getRGB(x, y) != page } }

    // Whether this frame's [rows] are [other]'s, pixel for pixel, on these [columns].
    private fun BufferedImage.same(
        other: BufferedImage,
        rows: IntRange,
        columns: IntRange = 0 until width,
    ): Boolean {
        val width = columns.last - columns.first + 1
        val height = rows.last - rows.first + 1
        return getRGB(columns.first, rows.first, width, height, null, 0, width)
            .contentEquals(other.getRGB(columns.first, rows.first, width, height, null, 0, width))
    }

    // The frame [millis] after the one at [index].
    private fun List<BufferedImage>.after(index: Int, millis: Int) =
        this[(index - 1 + millis / FrameMillis).coerceAtMost(lastIndex)]

    // What the list shows: the one-time section, open or not, and the recurring payments.
    private data class ListState(
        val recurring: List<PlannedPaymentRule>,
        val oneTimeExpanded: Boolean = true,
    )

    private companion object {
        val Bank = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR", id = UUID(0, 10))
        val Housing = category("Housing", Palette.Orange, 20)
        val Work = category("Work", Palette.Green, 21)

        val Concert = previewPlannedPaymentRule(
            account = Bank.id,
            title = "Concert",
            category = null,
            amount = 80.0,
            startDate = Instant.parse("2026-12-12T12:00:00Z"),
            type = TransactionType.EXPENSE,
        )
        val Rent = monthly("Rent", Housing.id, 750.0, TransactionType.EXPENSE)
        val Gym = monthly("Gym", null, 35.0, TransactionType.EXPENSE)
        val Salary = monthly("Salary", Work.id, 2_100.0, TransactionType.INCOME)

        // A concert to come, and three payments each month: the gym's between the rent and the salary.
        val Whole = ListState(recurring = listOf(Rent, Gym, Salary))

        fun category(name: String, color: Color, id: Long) = previewCategory(name, color, id = UUID(0, id))

        fun monthly(title: String, category: CategoryId?, amount: Double, type: TransactionType) =
            previewPlannedPaymentRule(
                account = Bank.id,
                title = title,
                category = category,
                amount = amount,
                startDate = Instant.parse("2026-12-01T12:00:00Z"),
                type = type,
                interval = 1 to IntervalType.MONTH,
            )

        /** November 16, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 16, 12, 0))
    }
}

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 600L

// Taller than the phone's screen, in px, so the list ends on it.
private const val ScreenHeight = 4_000

// Past a block's start corners, in px from the screen's start: its 16 dp to the side, then the
// 24.5 dp a 16 dp corner takes along its edge.
private const val PastCorners = 150

// How much of the ink counts as part of it.
private val Partly = 0.05..0.95
