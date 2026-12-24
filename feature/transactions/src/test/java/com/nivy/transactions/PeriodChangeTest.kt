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
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.design.system.colors.Palette
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.ui.testing.assertTurnsInPlace
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.firstChange
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.ui.testing.sameRow
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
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
 * category's under its name and the chart turn into the new ones where they are, and the history's
 * rows fade out and in where they are, in step with them. An account's balance stays as it is. The
 * same month's content changes at once. Content left from another month or another page, which the
 * state says isn't whole, is replaced at once, its rows too. Measured on frames 20 ms apart, the
 * state changing once the first frame is drawn, another month's content coming a tenth of a second
 * after its name, on a day none of the months is in, so that the × stays in the month's switcher.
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
    fun `another month takes the place of the one shown`() {
        // given
        val label = labelRows()
        val balance = rowsChangedBy(PageSample.State.copy(balance = 1_024.0))
        val rest = atRest(Later)

        // when: it has no chart, so its history comes where the chart was
        animate(to = Later)

        // then
        assertTrue("the account's balance stays as it is", frames.firstChange(balance) < 0)
        val figures = 0 until label.first
        frames.assertTurnsInPlace(rest, rows = figures)
        frames.assertRowsFadeInPlace(rest, rows = label.last + 1 until rest.height, beside = figures)
        assertTrue("it ends as at rest", frames.last().same(rest, 0 until rest.height))
    }

    @Test
    fun `a month's chart takes the place of the one shown`() {
        // given
        val label = labelRows()
        val from = PageSample.State.copy(periodChartExpanded = true)
        val to = Earlier.copy(periodChartExpanded = true)
        val history = rowsChangedBy(from.copy(history = Earlier.history), from)
        val rest = atRest(to)

        // when
        animate(from, to)

        // then
        val figures = 0 until label.first
        frames.assertTurnsInPlace(rest, rows = figures + (label.last + 1 until history.first))
        frames.assertRowsFadeInPlace(rest, rows = history.first until rest.height, beside = figures)
    }

    @Test
    fun `the chart comes in step with the figures next to a month without one`() {
        // given
        val label = labelRows()
        val history = rowsChangedBy(PageSample.State.copy(history = OtherHistory))
        val rest = atRest(PageSample.State)

        // when
        animate(from = Later, to = PageSample.State)

        // then
        val chart = label.last + 1 until history.first
        frames.assertRowsFadeInPlace(rest, rows = chart, beside = 0 until label.first)
    }

    @Test
    fun `a month that comes as the chart folds takes the place of the one shown`() {
        // given
        val label = labelRows()
        val rest = atRest(Later)

        // when: the chart folded as the month loads, which it does in less time than the fold takes
        animate(from = PageSample.State.copy(periodChartExpanded = true), to = Later)

        // then
        val figures = 0 until label.first
        val list = label.last + 1 until rest.height
        val change = frames.firstChange(figures)
        assertTrue("the chart is folding as the month comes", frames.firstChange(list) < change)
        frames.drop(change - 1).assertRowsFadeInPlace(rest, rows = list, beside = figures)
    }

    @Test
    fun `a payment overdue in both months goes where it is to its place`() {
        // given: it's under the chart in the one, and at the list's top in the other
        val label = labelRows()
        val from = PageSample.State.copy(periodChartExpanded = true).withOverdue()
        val to = Later.copy(periodChartExpanded = true).withOverdue()
        val rest = atRest(to)

        // when
        animate(from, to)

        // then
        frames.assertRowsFadeInPlace(rest, rows = label.last + 1 until rest.height, beside = 0 until label.first)
    }

    @Test
    fun `a category's figure changes with its month`() {
        // given
        val label = labelRows(CategoryNovember)
        val figure = rowsChangedBy(CategoryNovember.copy(balance = CategoryDecember.balance), from = CategoryNovember)
        val rest = atRest(CategoryDecember)

        // when
        animate(from = CategoryNovember, to = CategoryDecember)

        // then
        frames.assertTurnsInPlace(rest, rows = figure)
        frames.assertTurnsInPlace(rest, rows = 0 until label.first)
        assertTrue("it ends as at rest", frames.last().same(rest, 0 until rest.height))
    }

    @Test
    fun `the month's switcher keeps its place for TalkBack`() {
        // given
        val parts = mutableMapOf<String, Int>()

        // when
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            val root = LocalView.current as RootForTest
            Page {
                val state = changing(from = PageSample.State, to = Later)
                LaunchedEffect(Unit) {
                    while (true) {
                        withFrameNanos {}
                        root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false).forEach { node ->
                            node.config.getOrNull(SemanticsProperties.Text)?.let { parts[it.first().text] = node.id }
                        }
                    }
                }
                state
            }
        }

        // then: a part made anew is another to TalkBack, which loses its place
        assertEquals(parts.getValue("Nov 2026"), parts.getValue("Dec 2026"))
    }

    @Test
    fun `the same month's content changes at once`() {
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
        // as it is: one month isn't turning into another. The row added fades in, as rows do.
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
    fun `another page's chart goes at once`() {
        // given
        val other = PageSample.State.copy(history = OtherHistory, periodChart = null)
        val rest = atRest(other)

        // when
        animate(to = PageSample.State.copy(contentPeriod = null), then = other)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the page changes", change > 0)
        assertTrue("the frame it changes in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
    }

    @Test
    fun `back on the same page, a row gone still fades out`() {
        // given
        val more = PageSample.State.copy(history = (PageSample.State.history + EarlyBus).toImmutableList())

        // when, then
        assertRowFadesOut(from = PageSample.State, with = more, without = PageSample.State)
    }

    @Test
    fun `a row removed after a month change fades out`() {
        // given
        val more = Later.copy(history = (Later.history + Bus).toImmutableList())

        // when, then
        assertRowFadesOut(from = PageSample.State, with = more, without = Later)
    }

    @Test
    fun `a row removed after a month came as the chart folded fades out`() {
        // given: the chart folded as the month loads, which it does in less time than the fold takes
        val open = Earlier.copy(periodChartExpanded = true)
        val more = PageSample.State.copy(history = (PageSample.State.history + EarlyBus).toImmutableList())

        // when, then
        assertRowFadesOut(from = open, with = more, without = PageSample.State)
    }

    // Goes from a page to the one [with] a row, then, once that has settled, to the same [without] it.
    private fun assertRowFadesOut(from: TransactionsState, with: TransactionsState, without: TransactionsState) {
        val settled = atRest(with)
        val rest = atRest(without)
        val row = (0 until rest.height).filter { y -> !settled.sameRow(rest, y) }.runs().last()
        animate(from, to = with, then = without)
        val change = frames.indexOfFirst { it.same(settled, 0 until it.height) }
            .let { at -> at + frames.drop(at).firstChange(row) }
        assertTrue("the row is removed", change > 0)
        val removing = frames.after(change, 80)
        val shown = removing.ink(row) / settled.ink(row)
        assertTrue("80 ms in, the row is fading out: %.2f".format(shown), shown in Partly)
    }

    // Checks that the list's [rows] turn into [rest]'s where they are, one month's fading out over the page
    // as the other's fade in over it, so that no color is drawn but between theirs and the page's. A tenth of
    // a second in they've come as far as what changes [beside] them, no frame taking them most of the way, and
    // within 300 ms they're as at rest.
    private fun List<BufferedImage>.assertRowsFadeInPlace(rest: BufferedImage, rows: IntRange, beside: IntRange) {
        val old = first()
        val change = firstChange(rows)
        assertTrue("the rows change", change > 0)
        val astray = subList(change, change + 300 / FrameMillis).map { it.astray(old, rest, rows) }
        val edges = rows.count() * rest.width / EdgePixelsIn
        assertTrue("pixels drawn where neither month has them: $astray", astray.all { it <= edges })
        val steps = subList(change - 1, change + 300 / FrameMillis).map { it.come(old, rest, rows) }
        assertTrue("they never jump: $steps", steps.zipWithNext().all { (before, after) -> after - before < Jump })
        val midway = after(change, 100)
        val come = midway.come(old, rest, rows)
        assertTrue("100 ms in, the rows are on their way: %.2f".format(come), come in Partly)
        val others = midway.come(old, rest, beside)
        assertTrue("they're as far as what's beside them: %.2f, %.2f".format(come, others), abs(come - others) < Alike)
        val left = rows.firstOrNull { y -> !after(change, 300).sameRow(rest, y) }
        assertTrue("300 ms in, the rows are drawn as at rest, but for row $left", left == null)
    }

    // How many pixels of [rows] have a color that isn't between [old]'s, [rest]'s and the page's.
    private fun BufferedImage.astray(old: BufferedImage, rest: BufferedImage, rows: IntRange): Int =
        rows.sumOf { y ->
            val from = old.row(y)
            val to = rest.row(y)
            val pixels = row(y)
            pixels.indices.count { x -> pixels[x] != to[x] && pixels[x].astray(from[x], to[x], page) }
        }

    // Whether this color is out of the way between three others, in any of its channels.
    private fun Int.astray(a: Int, b: Int, c: Int): Boolean = Channels.any { shift ->
        fun Int.channel() = this shr shift and 0xFF
        channel() < minOf(a.channel(), b.channel(), c.channel()) - Rounding ||
            channel() > maxOf(a.channel(), b.channel(), c.channel()) + Rounding
    }

    // How far [rows] have come from [old] to [rest], of the whole way, over the pixels where one of the two
    // months has nothing on the page.
    private fun BufferedImage.come(old: BufferedImage, rest: BufferedImage, rows: IntRange): Double {
        var come = 0L
        var way = 0L
        rows.forEach { y ->
            val from = old.row(y)
            val to = rest.row(y)
            row(y).forEachIndexed { x, pixel ->
                if (from[x] != to[x] && (from[x] == page || to[x] == page)) {
                    come += colorDistance(pixel, from[x])
                    way += colorDistance(to[x], from[x])
                }
            }
        }
        return come.toDouble() / way
    }

    private fun BufferedImage.row(y: Int): IntArray = getRGB(0, y, width, 1, null, 0, width)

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
        then: TransactionsState = to,
    ) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) { Page { changing(from, to, then) } }
    }

    // [from] on the first frame, then [to] and, once that has settled, [then]: another month's name first,
    // the content of the one before still there, as it loads, its chart open or folded as [to]'s.
    @Composable
    private fun changing(
        from: TransactionsState,
        to: TransactionsState,
        then: TransactionsState = to,
    ): TransactionsState {
        var state by remember { mutableStateOf(from) }
        LaunchedEffect(Unit) {
            withFrameNanos {}
            if (to.period != from.period) {
                state = from.copy(
                    period = to.period,
                    contentPeriod = null,
                    periodChartExpanded = to.periodChartExpanded,
                )
                repeat(LoadMillis / FrameMillis) { withFrameNanos {} }
            }
            state = to
            repeat(SettleMillis / FrameMillis) { withFrameNanos {} }
            state = then
        }
        return state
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
}

// A day of 2024: none of the months the tests show is this month.
private val Elsewhen = FixedTimeProvider(LocalDateTime.of(2024, 1, 24, 12, 0))

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 900L

// How long another month's content takes to come, and a month change is given to settle, in ms: it's done in
// about a fifth of a second.
private const val LoadMillis = 100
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

// The month with a payment overdue since November's 20th.
private fun TransactionsState.withOverdue() = copy(
    overdue = persistentListOf(
        previewTransaction(
            type = TransactionType.EXPENSE,
            account = PageSample.Bank,
            amount = 9.99,
            time = Instant.parse("2026-11-20T12:00:00Z"),
            settled = false,
            title = "Music",
            id = UUID(0, 8),
        )
    ),
    overdueExpenses = 9.99,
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

// How much of the ink counts as part of it.
private val Partly = 0.05..0.95

// How much of the way is more than a frame takes at the change's fastest.
private const val Jump = 0.35

// A pixel's channels, how far a color made of two shares can be off in one of them, in its levels, and how
// many pixels there are to each on a curve's edge, which a layer smooths a little differently.
private val Channels = listOf(16, 8, 0)
private const val Rounding = 4
private const val EdgePixelsIn = 20_000

// How far apart two parts' shares of their ink can be and still be as visible.
private const val Alike = 0.1
