package com.nivy.home

import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.design.system.colors.Palette
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID
import kotlin.math.abs

/**
 * Another month picked, Home keeps what it shows of the old one whole while the state says it
 * isn't, until the new month's content is all there; then the list below the header changes by a
 * fade through, sliding the way time goes: a later month comes in from the end, an earlier one from
 * the start, its history's rows as visible as its totals. The same month's content changes where it
 * is. Content left from another month, which the state says isn't whole, is replaced at once.
 * Measured on frames 20 ms apart, the state changing once the first frame is drawn.
 */
@OptIn(ExperimentalAnimationApi::class, ExperimentalFoundationApi::class)
class HomeMonthChangeTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `Home waits for the month's content`() {
        // given
        val label = labelRows()
        val loading = January.copy(period = February, contentPeriod = null, stats = Later.stats)

        // when
        animate(to = loading)

        // then
        val old = frames.first()
        val outside = (0 until old.height).filter { it !in label }
        val changed = frames.indexOfFirst { frame -> outside.any { y -> !frame.same(old, y..y) } }
        assertTrue("outside the month's label, frame $changed isn't the first", changed < 0)
    }

    @Test
    fun `a later month fades through from the end`() {
        // given
        val label = labelRows()
        val rest = atRest(Later)

        // when
        animate(to = Later)

        // then
        val (start, atRest) = changing(rest, label)
        assertTrue("100 ms in, the new content lies toward the end: $start px, $atRest px at rest", start > atRest)
    }

    @Test
    fun `an earlier month comes from the start`() {
        // given
        val label = labelRows()
        val rest = atRest(Earlier)

        // when
        animate(to = Earlier)

        // then
        val (start, atRest) = changing(rest, label)
        assertTrue("100 ms in, the new content lies toward the start: $start px, $atRest px at rest", start < atRest)
    }

    @Test
    fun `the same month's content changes where it is`() {
        // given
        val new = January.copy(balance = BigDecimal("1024"))
        val rest = atRest(new)

        // when
        animate(to = new)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the content changes", change > 0)
        assertTrue("the frame it changes in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
    }

    @Test
    fun `a row added after a month change fades in`() {
        // given
        val more = Later.copy(
            history = (Later.history + history(LocalDate.of(2023, 2, 1), "Bus", 2.5, id = 4)).toImmutableList()
        )
        val settled = atRest(Later)
        val rest = atRest(more)
        val row = (0 until rest.height).filter { y -> !settled.same(rest, y..y) }.runs()
        val added = row.first().first..row.last().last
        val page = rest.getRGB(0, rest.height - 1)

        // when
        animate(to = Later, then = more)

        // then
        val change = frames.indexOfFirst { it.same(settled, 0 until it.height) }
            .let { at -> at + frames.drop(at).indexOfFirst { !it.same(settled, added) } }
        assertTrue("the row is added", change > 0)
        val adding = frames.after(change, 60)
        val shown = adding.ink(added, page) / rest.ink(added, page)
        assertTrue("60 ms in, the row is fading in: %.2f".format(shown), shown in Partly)
        assertTrue("the rest of the list is whole", adding.same(rest, 0 until added.first))
    }

    @Test
    fun `another month's content, left from before, is replaced at once`() {
        // given
        val left = January.copy(period = February, contentPeriod = null)
        val rest = atRest(Later)

        // when
        animate(from = left, to = Later)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the content changes", change > 0)
        assertTrue("the frame it changes in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
    }

    // What a month change has in common, checked against [rest], [label] the month's label: the
    // totals fade out, the new month comes in to its place, its history's last row as visible as its
    // totals. Returns where the totals start on their middle row, 100 ms in and at rest.
    private fun changing(rest: BufferedImage, label: IntRange): Pair<Int, Int> {
        val old = frames.first()
        val page = rest.getRGB(0, rest.height - 1)
        val changed = (label.last + 1 until rest.height).filter { y -> !old.same(rest, y..y) }.runs()
        val totals = changed.first()
        val row = changed.last()
        val change = frames.indexOfFirst { !it.same(old, totals) }
        assertTrue("the totals change", change > 0)
        val fading = frames.after(change, 40).ink(totals, page) / old.ink(totals, page)
        assertTrue("40 ms in, the totals are fading: %.2f".format(fading), fading in Partly)
        val arriving = frames.after(change, 100)
        val coming = arriving.ink(totals, page) / rest.ink(totals, page)
        assertTrue("100 ms in, the new totals are coming in: %.2f".format(coming), coming in Partly)
        val rowComing = arriving.ink(row, page) / rest.ink(row, page)
        assertTrue(
            "100 ms in, the history's row is as visible as the totals: %.2f, %.2f".format(rowComing, coming),
            abs(rowComing - coming) < Alike,
        )
        val done = frames.after(change, 360)
        assertTrue("360 ms in, the new month is drawn as at rest", done.same(rest, 0 until rest.height))
        val middle = (totals.first + totals.last) / 2
        return arriving.start(middle, page) to rest.start(middle, page)
    }

    // The rows of the month's label, found where January's Home and the same Home under February
    // differ.
    private fun labelRows(): IntRange {
        val before = atRest(January)
        val after = atRest(January.copy(period = February, contentPeriod = February))
        val rows = (0 until before.height).filter { y -> !before.same(after, y..y) }
        assertTrue("the label changes", rows.isNotEmpty())
        return rows.first()..rows.last()
    }

    // [from], then [to], once the first frame is drawn; then [then], once [to] has settled.
    private fun animate(from: HomeState = January, to: HomeState, then: HomeState? = null) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            Home {
                var state by remember { mutableStateOf(from) }
                LaunchedEffect(Unit) {
                    withFrameNanos {}
                    state = to
                    if (then != null) {
                        repeat(SettleMillis / FrameMillis) { withFrameNanos {} }
                        state = then
                    }
                }
                state
            }
        }
    }

    // [state] drawn as it rests, the frames taken so far dropped.
    private fun atRest(state: HomeState): BufferedImage {
        paparazzi.snapshot { Home { state } }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    @Composable
    private fun Home(state: @Composable () -> HomeState) {
        NivyPreview(theme = Theme.LIGHT, timeProvider = Today) {
            NivyMaterial3Preview {
                HomeUi(uiState = state(), onEvent = {})
            }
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

// How long a month change is given to settle, in ms: it's done in about a fifth of a second.
private const val SettleMillis = 500

// January 24, 2023, noon, in UTC: the sample's month is this one.
private val Today = FixedTimeProvider(LocalDateTime.of(2023, 1, 24, 12, 0))

private val Bank = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR", id = UUID(0, 10))

// Bank's expense on [day], [title] for [amount]: the day's divider, then the expense.
private fun history(day: LocalDate, title: String, amount: Double, id: Long) = persistentListOf(
    TransactionHistoryDateDivider(day, income = 0.0, expenses = amount),
    TransactionHistoryEntry(
        previewTransaction(
            type = TransactionType.EXPENSE,
            account = Bank,
            amount = amount,
            time = day.atTime(12, 0).toInstant(ZoneOffset.UTC),
            title = title,
            id = UUID(0, id),
        )
    ),
)

// The sample's month, and the months either side of it, each with its own totals and history.
private val February = TimePeriod(month = Month.fromMonthValue(2), year = 2023)
private val December = TimePeriod(month = Month.fromMonthValue(12), year = 2022)
private val January = SampleHomeState.copy(
    baseData = SampleHomeState.baseData.copy(baseCurrency = "EUR", accounts = persistentListOf(Bank)),
    balance = BigDecimal("2419.50"),
    stats = IncomeExpensePair(income = BigDecimal("1910"), expense = BigDecimal("1255.59")),
    history = history(LocalDate.of(2023, 1, 24), "Coffee", 3.8, id = 1),
)
private val Later = January.copy(
    period = February,
    contentPeriod = February,
    stats = IncomeExpensePair(income = BigDecimal("2040"), expense = BigDecimal("1312.4")),
    history = history(LocalDate.of(2023, 2, 2), "Lunch", 12.4, id = 2),
)
private val Earlier = January.copy(
    period = December,
    contentPeriod = December,
    stats = IncomeExpensePair(income = BigDecimal("1850"), expense = BigDecimal("1406.2")),
    history = history(LocalDate.of(2022, 12, 30), "Groceries", 64.2, id = 3),
)

// The same account and month, with enough rows to scroll the header off the screen.
internal val ScrollableHome = January.copy(
    history = (24 downTo 17).flatMap { day ->
        history(LocalDate.of(2023, 1, day), "Coffee", 3.8, id = day.toLong())
    }.toImmutableList(),
)

// How much of the ink counts as part of it.
private val Partly = 0.05..0.95

// How far apart two parts' shares of their ink can be and still be as visible.
private const val Alike = 0.1
