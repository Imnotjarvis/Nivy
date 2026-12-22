package com.nivy.transactions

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
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.design.system.colors.Palette
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import kotlin.math.abs

/**
 * Another month picked, the page keeps what it shows of the old one whole while the state says it
 * isn't, until the new month's content is all there; then the figures in the header's cards, a
 * category's under its name, the chart and the history change by a fade through, sliding the way
 * time goes: a later month comes in from the end, an earlier one from the start. An account's balance
 * stays as it is. The same month's content changes where it is. Content left from another month or
 * another page, which the state says isn't whole, is replaced at once, its rows too. Measured on
 * frames 20 ms apart, the state changing once the first frame is drawn, on a day none of the months
 * is in, so that the × stays in the month's switcher.
 */
class PeriodChangeTest {
    private val frames = mutableListOf<BufferedImage>()
    private var page = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `the page waits for the month's content`() {
        // given
        val label = labelRows()
        val loading = PageSample.State.copy(
            period = December,
            contentPeriod = null,
            income = Later.income,
            history = Later.history,
        )

        // when
        animate(to = loading)

        // then
        val old = frames.first()
        val outside = (0 until old.height).filter { it !in label }
        val changed = frames.indexOfFirst { frame -> outside.any { y -> !frame.same(old, y..y) } }
        assertTrue("outside the month's switcher, frame $changed isn't the first", changed < 0)
    }

    @Test
    fun `a later month fades through from the end`() {
        // given
        val label = labelRows()
        val balance = rowsChangedBy(PageSample.State.copy(balance = 1_024.0))
        val rest = atRest(Later)

        // when
        animate(to = Later)

        // then
        val (start, atRest) = changing(rest, label)
        assertTrue("100 ms in, the new content lies toward the end: $start px, $atRest px at rest", start > atRest)
        assertTrue("the account's balance stays as it is", frames.all { it.same(frames.first(), balance) })
    }

    @Test
    fun `a category's figure changes with its month`() {
        // given
        val label = labelRows(CategoryNovember)
        val rest = atRest(CategoryDecember)

        // when
        animate(from = CategoryNovember, to = CategoryDecember)

        // then
        val old = frames.first()
        val figure = (0 until label.first).filter { y -> !old.same(rest, y..y) }.runs().first()
        val change = frames.indexOfFirst { !it.same(old, figure) }
        assertTrue("the figure changes", change > 0)
        val fading = frames.after(change, 40).headerInk(figure) / old.headerInk(figure)
        assertTrue("40 ms in, the figure is fading: %.2f".format(fading), fading in Partly)
        val done = frames.after(change, 360)
        assertTrue("360 ms in, the new month is drawn as at rest", done.same(rest, 0 until rest.height))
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
    fun `the new month's history is as visible as its figures`() {
        // given
        val label = labelRows()
        val rest = atRest(Later)

        // when
        animate(to = Later)

        // then
        val old = frames.first()
        val figures = (0 until label.first).filter { y -> !old.same(rest, y..y) }
        val change = frames.indexOfFirst { frame -> figures.any { y -> !frame.same(old, y..y) } }
        assertTrue("the figures change", change > 0)
        // The new month's last rows that changed: below them, the old month's history may run on
        // over what's now the empty page.
        val row = (label.last + 1 until rest.height).filter { y -> !old.same(rest, y..y) && rest.drawsOn(y) }
            .runs().last()
        val arriving = frames.after(change, 100)
        val coming = arriving.figureInk(figures) / rest.figureInk(figures)
        val rowComing = arriving.ink(row) / rest.ink(row)
        assertTrue(
            "100 ms in, the history's row is as visible as the figures: %.2f, %.2f".format(rowComing, coming),
            abs(rowComing - coming) < Alike,
        )
    }

    @Test
    fun `a row removed after a month change fades out`() {
        // given
        val more = Later.copy(history = (Later.history + Bus).toImmutableList())
        val settled = atRest(more)
        val rest = atRest(Later)
        val row = (0 until rest.height).filter { y -> !settled.same(rest, y..y) }.runs().last()

        // when
        animate(to = more, then = Later)

        // then
        val change = frames.indexOfFirst { it.same(settled, 0 until it.height) }
            .let { at -> at + frames.drop(at).indexOfFirst { !it.same(settled, row) } }
        assertTrue("the row is removed", change > 0)
        val removing = frames.after(change, 80)
        val shown = removing.ink(row) / settled.ink(row)
        assertTrue("80 ms in, the row is fading out: %.2f".format(shown), shown in Partly)
    }

    @Test
    fun `the same month's content changes where it is`() {
        // given
        val new = PageSample.State.copy(history = MoreHistory)
        val rest = atRest(new)

        // when
        animate(to = new)

        // then
        val old = frames.first()
        val changed = (0 until rest.height).filter { y -> !old.same(rest, y..y) }
        val change = frames.indexOfFirst { !it.same(old, 0 until it.height) }
        assertTrue("the content changes", change > 0)
        // The day's total, there before and after, is the new one at once, and what's above it stays
        // as it is: the month doesn't fade through. The row added fades in, as rows do.
        assertTrue("the day's total changes in one frame", frames[change].same(rest, changed.runs().first()))
        assertTrue("what doesn't change stays as it is", frames.all { it.same(old, 0 until changed.first()) })
        assertTrue("300 ms in, the page is drawn as at rest", frames.after(change, 300).same(rest, 0 until rest.height))
    }

    @Test
    fun `another month's content, left from before, is replaced at once`() {
        // given
        val left = Earlier.copy(period = PageSample.November, contentPeriod = null)
        val rest = atRest(PageSample.State)

        // when
        animate(from = left, to = PageSample.State)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the content changes", change > 0)
        assertTrue("the frame it changes in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
    }

    @Test
    fun `another page's rows don't fade as this page's arrive`() {
        // given
        val other = PageSample.State.copy(history = OtherHistory)
        val rest = atRest(other)

        // when
        animate(to = PageSample.State.copy(contentPeriod = null), then = other)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the rows change", change > 0)
        val moving = frames.drop(change).indexOfFirst { !it.same(rest, 0 until rest.height) }
        assertTrue("${moving * FrameMillis} ms after the rows arrive, the page isn't as at rest", moving < 0)
    }

    @Test
    fun `back on the same page, a row gone still fades out`() {
        // given
        val more = PageSample.State.copy(history = (PageSample.State.history + EarlyBus).toImmutableList())
        val settled = atRest(more)
        val rest = atRest(PageSample.State)
        val row = (0 until rest.height).filter { y -> !settled.same(rest, y..y) }.runs().last()

        // when
        animate(to = more, then = PageSample.State)

        // then
        val change = frames.indexOfFirst { it.same(settled, 0 until it.height) }
            .let { at -> at + frames.drop(at).indexOfFirst { !it.same(settled, row) } }
        assertTrue("the row is removed", change > 0)
        val removing = frames.after(change, 80)
        val shown = removing.ink(row) / settled.ink(row)
        assertTrue("80 ms in, the row is fading out: %.2f".format(shown), shown in Partly)
    }

    // What a month change has in common, checked against [rest], [label] the switcher's label: the
    // figures in the cards fade out, the new month comes in to its place. Returns where the new
    // content starts on its first row that changed, 100 ms in and at rest.
    private fun changing(rest: BufferedImage, label: IntRange): Pair<Int, Int> {
        val old = frames.first()
        val figures = (0 until label.first).filter { y -> !old.same(rest, y..y) }
        val change = frames.indexOfFirst { frame -> figures.any { y -> !frame.same(old, y..y) } }
        assertTrue("the figures change", change > 0)
        val fading = frames.after(change, 40).figureInk(figures) / old.figureInk(figures)
        assertTrue("40 ms in, the figures are fading: %.2f".format(fading), fading in Partly)
        val content = (label.last + 1 until rest.height).filter { y -> !old.same(rest, y..y) }.runs().first()
        val arriving = frames.after(change, 100)
        val coming = arriving.ink(content) / rest.ink(content)
        assertTrue("100 ms in, the new content is coming in: %.2f".format(coming), coming in Partly)
        val done = frames.after(change, 360)
        assertTrue("360 ms in, the new month is drawn as at rest", done.same(rest, 0 until rest.height))
        // The middle one of them the new month draws on: where the old month's content was, the new
        // one's may leave the page empty.
        val row = content.filter { y -> rest.drawsOn(y) }.let { it[it.size / 2] }
        return arriving.start(row) to rest.start(row)
    }

    // The rows of the month's switcher where its label is, found where [november]'s page and the
    // same page under December's or October's switcher differ: between them, all the rows a month's
    // name draws on, a round letter's top too.
    private fun labelRows(november: TransactionsState = PageSample.State): IntRange {
        val rows = listOf(December, October).map { month ->
            rowsChangedBy(november.copy(period = month, contentPeriod = month), from = november)
        }
        return IntRange(rows.minOf { it.first }, rows.maxOf { it.last })
    }

    // The rows from the first to the last that differ between [from] and [state] drawn at rest.
    private fun rowsChangedBy(state: TransactionsState, from: TransactionsState = PageSample.State): IntRange {
        val before = atRest(from)
        val after = atRest(state)
        val rows = (0 until before.height).filter { y -> !before.same(after, y..y) }
        assertTrue("something changes", rows.isNotEmpty())
        return rows.first()..rows.last()
    }

    // [from], then [to], once the first frame is drawn; then [then], once [to] has settled.
    private fun animate(
        from: TransactionsState = PageSample.State,
        to: TransactionsState,
        then: TransactionsState? = null,
    ) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            Page {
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
    private fun atRest(state: TransactionsState): BufferedImage {
        paparazzi.snapshot { Page { state } }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    @Composable
    private fun Page(state: @Composable () -> TransactionsState) {
        NivyPreview(theme = Theme.LIGHT, timeProvider = Elsewhen) {
            NivyMaterial3Preview {
                page = MaterialTheme.colorScheme.surface.toArgb()
                SamplePage(state())
            }
        }
    }

    // The most ink in the income card on [rows]: the color furthest from the card's own.
    private fun BufferedImage.figureInk(rows: List<Int>): Double = rows.maxOf { y ->
        val card = getRGB(px(CardStart), y)
        (px(CardStart) until px(CardEnd)).maxOf { x -> colorDistance(getRGB(x, y), card) }
    }.toDouble()

    // The most ink in the header on [rows]: the color furthest from the header's own, at its start.
    private fun BufferedImage.headerInk(rows: IntRange): Double = rows.maxOf { y ->
        val header = getRGB(px(HeaderStart), y)
        (0 until width).maxOf { x -> colorDistance(getRGB(x, y), header) }
    }.toDouble()

    // The most ink among [rows]: the color furthest from the page's.
    private fun BufferedImage.ink(rows: Iterable<Int>): Double =
        rows.maxOf { y -> (0 until width).maxOf { x -> colorDistance(getRGB(x, y), page) } }.toDouble()

    // Where something is first drawn on [row], from the screen's start.
    private fun BufferedImage.start(row: Int): Int = (0 until width).first { x -> getRGB(x, row) != page }

    // Whether anything is drawn on [row].
    private fun BufferedImage.drawsOn(row: Int): Boolean = (0 until width).any { x -> getRGB(x, row) != page }

    // Whether this frame's [rows] are [other]'s, pixel for pixel.
    private fun BufferedImage.same(other: BufferedImage, rows: IntRange): Boolean {
        val height = rows.last - rows.first + 1
        return getRGB(0, rows.first, width, height, null, 0, width)
            .contentEquals(other.getRGB(0, rows.first, width, height, null, 0, width))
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

// How long a month change is given to settle, in ms: it's done in about a fifth of a second.
private const val SettleMillis = 500

// The months either side of the sample's, with their own figures and history: December's ahead of
// today, so without a chart; October's over, its chart drawn to its end.
private val December = TimePeriod(month = Month.fromMonthValue(12), year = 2026)
private val October = TimePeriod(month = Month.fromMonthValue(10), year = 2026)
private val Later = PageSample.State.copy(
    period = December,
    contentPeriod = December,
    income = 2_040.0,
    expenses = 1_312.4,
    history = persistentListOf(
        TransactionHistoryDateDivider(LocalDate.of(2026, 12, 2), income = 0.0, expenses = 12.4),
        TransactionHistoryEntry(
            previewTransaction(
                type = TransactionType.EXPENSE,
                account = PageSample.Bank,
                amount = 12.4,
                time = Instant.parse("2026-12-02T12:00:00Z"),
                title = "Lunch",
                id = UUID(0, 2),
            )
        ),
    ),
    periodChart = null,
)
private val Earlier = PageSample.State.copy(
    period = October,
    contentPeriod = October,
    income = 1_850.0,
    expenses = 1_406.2,
    history = persistentListOf(
        TransactionHistoryDateDivider(LocalDate.of(2026, 10, 30), income = 0.0, expenses = 64.2),
        TransactionHistoryEntry(
            previewTransaction(
                type = TransactionType.EXPENSE,
                account = PageSample.Bank,
                amount = 64.2,
                time = Instant.parse("2026-10-30T17:00:00Z"),
                title = "Groceries",
                id = UUID(0, 3),
            )
        ),
    ),
    periodChart = accountChart(
        days = LocalDate.of(2026, 10, 1)..LocalDate.of(2026, 10, 31),
        today = PageSample.nov(24),
        flows = listOf(
            Flow(LocalDate.of(2026, 10, 1), expense = 550.0),
            Flow(LocalDate.of(2026, 10, 10), income = 1_850.0),
            Flow(LocalDate.of(2026, 10, 30), expense = 856.2),
        ),
    ),
)

// A bus ticket on December's 2nd, after its lunch: the day's total is left as it is, so only the row
// changes.
private val Bus = TransactionHistoryEntry(
    previewTransaction(
        type = TransactionType.EXPENSE,
        account = PageSample.Bank,
        amount = 2.5,
        time = Instant.parse("2026-12-02T08:00:00Z"),
        title = "Bus",
        id = UUID(0, 5),
    )
)

// A bus ticket on November's 24th, before the coffee: the day's total is left as it is, so only the
// row changes.
private val EarlyBus = TransactionHistoryEntry(
    previewTransaction(
        type = TransactionType.EXPENSE,
        account = PageSample.Bank,
        amount = 2.5,
        time = Instant.parse("2026-11-24T07:00:00Z"),
        title = "Bus",
        id = UUID(0, 6),
    )
)

// Another page's November: a taxi on the 20th.
private val OtherHistory = persistentListOf(
    TransactionHistoryDateDivider(LocalDate.of(2026, 11, 20), income = 0.0, expenses = 18.0),
    TransactionHistoryEntry(
        previewTransaction(
            type = TransactionType.EXPENSE,
            account = PageSample.Bank,
            amount = 18.0,
            time = Instant.parse("2026-11-20T22:00:00Z"),
            title = "Taxi",
            id = UUID(0, 7),
        )
    ),
)

// November's history with another coffee the same day.
private val MoreHistory = persistentListOf(
    TransactionHistoryDateDivider(LocalDate.of(2026, 11, 24), income = 0.0, expenses = 7.6),
    TransactionHistoryEntry(
        previewTransaction(
            type = TransactionType.EXPENSE,
            account = PageSample.Bank,
            amount = 3.8,
            time = Instant.parse("2026-11-24T15:00:00Z"),
            title = "Coffee",
            id = UUID(0, 4),
        )
    ),
    TransactionHistoryEntry(PageSample.Coffee),
)

// A restaurants category's page in November and December: its figure is what it took out.
private val Restaurants = previewCategory("Restaurants", Palette.Orange, "restaurant", id = UUID(9, 1))
private val CategoryNovember = PageSample.State.copy(
    account = null,
    category = Restaurants,
    income = 0.0,
    expenses = 64.2,
    balance = 64.2,
    periodChart = null,
)
private val CategoryDecember = Later.copy(
    account = null,
    category = Restaurants,
    income = 0.0,
    expenses = 82.5,
    balance = 82.5,
)

// Where the header's own color is looked for, in dp from the screen's start: before its text.
private const val HeaderStart = 8.0

// Where the income card's figures are looked for, in dp from the screen's start: the card starts
// 16 dp in, its figures 40 dp in, and it ends before the screen's middle.
private const val CardStart = 24.0
private const val CardEnd = 190.0

// How much of the ink counts as part of it.
private val Partly = 0.05..0.95

// How far apart two parts' shares of their ink can be and still be as visible.
private const val Alike = 0.1
