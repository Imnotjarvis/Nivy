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
import com.nivy.ui.testing.after
import com.nivy.ui.testing.assertRowsFadeInPlace
import com.nivy.ui.testing.assertTurnsInPlace
import com.nivy.ui.testing.firstChange
import com.nivy.ui.testing.ink
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.ui.testing.same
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

/**
 * Another month picked, the page keeps what it shows of the old one whole while the state says it
 * isn't, until the new month's content is all there; then the figures in the header's cards, a
 * category's under its name and the chart turn into the new ones where they are, and the history's
 * rows fade out and in where they are, in step with them. An account's balance stays as it is. The
 * same month's content changes at once. Before the page's first whole content, nothing shows, and it comes
 * at once. Measured on frames 20 ms apart, the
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
            content = PageSample.Content.copy(income = Later.content.income, history = Later.content.history),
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
        val balance = rowsChangedBy(PageSample.State.copy(content = PageSample.Content.copy(balance = 1_024.0)))
        val rest = atRest(Later)

        // when: it has no chart, so its history comes where the chart was
        animate(to = Later)

        // then
        assertTrue("the account's balance stays as it is", frames.firstChange(balance) < 0)
        val figures = 0 until label.first
        frames.assertTurnsInPlace(rest, rows = figures)
        frames.assertRowsFadeInPlace(rest, page, rows = label.last + 1 until rest.height, beside = figures)
        assertTrue("it ends as at rest", frames.last().same(rest, 0 until rest.height))
    }

    @Test
    fun `a month's chart takes the place of the one shown`() {
        // given
        val label = labelRows()
        val from = PageSample.State.copy(periodChartExpanded = true)
        val to = Earlier.copy(periodChartExpanded = true)
        val history = rowsChangedBy(from.copy(content = from.content.copy(history = Earlier.content.history)), from)
        val rest = atRest(to)

        // when
        animate(from, to)

        // then
        val figures = 0 until label.first
        frames.assertTurnsInPlace(rest, rows = figures + (label.last + 1 until history.first))
        frames.assertRowsFadeInPlace(rest, page, rows = history.first until rest.height, beside = figures)
    }

    @Test
    fun `the chart comes in step with the figures next to a month without one`() {
        // given
        val label = labelRows()
        val history = rowsChangedBy(PageSample.State.copy(content = PageSample.Content.copy(history = OtherHistory)))
        val rest = atRest(PageSample.State)

        // when
        animate(from = Later, to = PageSample.State)

        // then
        val chart = label.last + 1 until history.first
        frames.assertRowsFadeInPlace(rest, page, rows = chart, beside = 0 until label.first)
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
        frames.drop(change - 1).assertRowsFadeInPlace(rest, page, rows = list, beside = figures)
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
        frames.assertRowsFadeInPlace(rest, page, rows = label.last + 1 until rest.height, beside = 0 until label.first)
    }

    @Test
    fun `a category's figure changes with its month`() {
        // given
        val label = labelRows(CategoryNovember)
        val inDecember = CategoryNovember.content.copy(balance = CategoryDecember.content.balance)
        val figure = rowsChangedBy(CategoryNovember.copy(content = inDecember), from = CategoryNovember)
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
        val new = PageSample.State.copy(content = PageSample.Content.copy(history = MoreHistory))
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
    fun `another month's content, left from before, doesn't show, and the month's comes at once`() {
        // given
        val left = Earlier.copy(period = PageSample.November)
        val rest = atRest(PageSample.State)

        // when
        animate(from = left, to = PageSample.State)

        // then
        val first = frames.first()
        val plain = (0 until first.height).all { y -> first.row(y).all { it == first.getRGB(0, 0) } }
        assertTrue("nothing left shows", plain)
        val change = frames.indexOfFirst { !it.same(first, 0 until it.height) }
        assertTrue("the content comes", change > 0)
        assertTrue("the frame it comes in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
    }

    @Test
    fun `back on the same page, a row gone still fades out`() {
        // given
        val more = PageSample.State.withRow(EarlyBus)

        // when, then
        assertRowFadesOut(from = PageSample.State, with = more, without = PageSample.State)
    }

    @Test
    fun `a row removed after a month change fades out`() {
        // given
        val more = Later.withRow(Bus)

        // when, then
        assertRowFadesOut(from = PageSample.State, with = more, without = Later)
    }

    @Test
    fun `a row removed after a month came as the chart folded fades out`() {
        // given: the chart folded as the month loads, which it does in less time than the fold takes
        val open = Earlier.copy(periodChartExpanded = true)
        val more = PageSample.State.withRow(EarlyBus)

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
        val shown = removing.ink(row, page) / settled.ink(row, page)
        assertTrue("80 ms in, the row is fading out: %.2f".format(shown), shown in Partly)
    }

    private fun BufferedImage.row(y: Int): IntArray = getRGB(0, y, width, 1, null, 0, width)

    // The rows of the month's switcher where its label is, found where [november]'s page and the
    // same page under December's or October's switcher differ: between them, all the rows a month's
    // name draws on, a round letter's top too.
    private fun labelRows(november: TransactionsState = PageSample.State): IntRange {
        val rows = listOf(December, October).map { month ->
            rowsChangedBy(
                november.copy(period = month, content = november.content.copy(period = month)),
                from = november,
            )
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
                state = from.copy(period = to.period, periodChartExpanded = to.periodChartExpanded)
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
    content = PageSample.Content.copy(
        period = December,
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
        chart = null,
    ),
)
private val Earlier = PageSample.State.copy(
    period = October,
    content = PageSample.Content.copy(
        period = October,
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
        chart = accountChart(
            days = LocalDate.of(2026, 10, 1)..LocalDate.of(2026, 10, 31),
            today = PageSample.nov(24),
            flows = listOf(
                Flow(LocalDate.of(2026, 10, 1), expense = 550.0),
                Flow(LocalDate.of(2026, 10, 10), income = 1_850.0),
                Flow(LocalDate.of(2026, 10, 30), expense = 856.2),
            ),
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

private fun TransactionsState.withRow(row: TransactionHistoryEntry) =
    copy(content = content.copy(history = (content.history + row).toImmutableList()))

// The month with a payment overdue since November's 20th.
private fun TransactionsState.withOverdue() = copy(
    content = content.copy(
        overdue = Due(
            transactions = persistentListOf(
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
            expenses = 9.99,
        ),
    ),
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
    content = PageSample.Content.copy(
        account = null,
        category = Restaurants,
        income = 0.0,
        expenses = 64.2,
        balance = 64.2,
        chart = null,
    ),
)
private val CategoryDecember = Later.copy(
    content = Later.content.copy(
        account = null,
        category = Restaurants,
        income = 0.0,
        expenses = 82.5,
        balance = 82.5,
    ),
)

// How much of the ink counts as part of it.
private val Partly = 0.05..0.95
