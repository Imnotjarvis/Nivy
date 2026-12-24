package com.nivy.home

import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.design.system.colors.Palette
import com.nivy.domain.RootScreen
import com.nivy.home.customerjourney.CustomerJourneyCardsProvider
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
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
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
 * isn't, until the new month's content is all there; then the month's totals turn into the new ones
 * where they are, and its history's rows fade out and in where they are, in step with them. The
 * header and the balance stay as they were, and a page scrolled down stays where it was. The same
 * month's content changes at once. Content left from another month, which the state says isn't
 * whole, is replaced at once. Measured on frames 20 ms apart, the state changing once the first
 * frame is drawn, another month's content coming a tenth of a second after its name.
 */
class HomeMonthChangeTest {
    private val frames = mutableListOf<BufferedImage>()
    private var page = 0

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
    fun `another month takes the place of the one shown`() {
        // given
        val label = labelRows()
        val balance = rowsChangedBy(January.copy(balance = BigDecimal("1024")))
        val history = rowsChangedBy(January.copy(history = Later.history))
        val rest = atRest(Later)

        // when
        animate(to = Later)

        // then
        assertTrue("the balance stays as it was", frames.firstChange(label.last + 1..balance.last) < 0)
        val totals = balance.last + 1 until history.first
        frames.assertTurnsInPlace(rest, rows = totals)
        frames.assertRowsFadeInPlace(rest, rows = history.first until rest.height, beside = totals)
        assertTrue("it ends as at rest", frames.last().same(rest, 0 until rest.height))
    }

    @Test
    fun `a longer month's rows come where they are, and go there`() {
        // given: a month with more days than the other
        val history = rowsChangedBy(January.copy(history = Longer.history))
        val rest = atRest(Longer)
        val totals = labelRows().last + 1 until history.first

        // when
        animate(to = Longer)

        // then
        frames.assertRowsFadeInPlace(rest, rows = history.first until rest.height, beside = totals)

        // when
        val back = atRest(January)
        animate(from = Longer, to = January)

        // then
        frames.assertRowsFadeInPlace(back, rows = history.first until rest.height, beside = totals)
    }

    @Test
    fun `a month picked as another comes in goes on from there`() {
        // given
        val rest = atRest(January)
        val other = atRest(Later)
        val below = labelRows().last + 1 until rest.height

        // when: back to the month it was, 100 ms after another comes in
        animate(to = Later, then = January, after = OvertakenMillis)

        // then
        val come = frames.map { it.come(rest, other, below) }
        assertTrue("the other month comes in: $come", come.max() > 0.5)
        assertTrue("it never jumps: $come", come.zipWithNext().all { (before, after) -> abs(after - before) < Jump })
        assertTrue("it ends as it was", frames.last().same(rest, 0 until rest.height))
    }

    @Test
    fun `a page scrolled down stays where it was`() {
        // given: past the header and the totals, and part way down a row
        val scrolled = @Composable { rememberLazyListState(ScrolledTo, ScrolledPast) }
        val february = Later.copy(history = days(LocalDate.of(2023, 2, 24)))
        val rest = atRest(february, scrolled)
        val old = atRest(ScrollableHome, scrolled)

        // when
        animate(from = ScrollableHome, to = february, listState = scrolled)

        // then
        assertTrue("it starts scrolled down", frames.first().same(old, 0 until old.height))
        frames.assertRowsFadeInPlace(rest, rows = 0 until rest.height)
    }

    @Test
    fun `a card goes where it is to its place under the month's lines`() {
        // given: a month with nothing in or out, so without the line over the card
        val cards = persistentListOf(CustomerJourneyCardsProvider.addPlannedPaymentCard())
        val from = January.copy(customerJourneyCards = cards)
        val to = Later.copy(customerJourneyCards = cards, stats = IncomeExpensePair.zero())
        val label = labelRows()
        val rest = atRest(to)

        // when
        animate(from, to)

        // then
        frames.assertRowsFadeInPlace(rest, rows = label.last + 1 until rest.height)
    }

    @Test
    fun `rows in both months go where they are to their places`() {
        // given: a month with a payment upcoming over the two overdue, and one with neither that nor its lines
        val from = FullHome.copy(overdue = FullHome.overdue.copy(expanded = true))
        val to = from.copy(
            period = February,
            contentPeriod = February,
            stats = IncomeExpensePair.zero(),
            leftADay = null,
            upcoming = SampleHomeState.upcoming,
            history = Later.history,
        )
        val label = labelRows()
        val rest = atRest(to)

        // when
        animate(from, to)

        // then
        frames.assertRowsFadeInPlace(rest, rows = label.last + 1 until rest.height)
    }

    @Test
    fun `a month that comes as the search bar is part way takes the place of the one shown`() {
        // given
        val label = labelRows()
        val history = rowsChangedBy(January.copy(history = Later.history))
        val old = atRest(January)
        var pulled = 0

        // when: a finger pulls the bar part way out as the month loads, and holds it there
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            val view = LocalView.current
            Home {
                var state by remember { mutableStateOf(January) }
                LaunchedEffect(Unit) {
                    withFrameNanos {}
                    state = January.copy(period = February, contentPeriod = null)
                    view.pull(PartWay)
                    pulled = frames.lastIndex
                    state = Later
                }
                state
            }
        }

        // then
        val down = frames[pulled].lastInk() - old.lastInk()
        assertTrue("the bar is part way: $down px", down in 1 until SearchSlot)
        val rows = history.first + down until old.height
        val totals = label.last + 1 + down until rows.first
        frames.drop(pulled).assertRowsFadeInPlace(rest = frames.last(), rows = rows, beside = totals)
    }

    @Test
    fun `the header's month keeps its place for TalkBack`() {
        // given
        val parts = mutableMapOf<String, Int>()

        // when
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            val root = LocalView.current as RootForTest
            Home {
                val state = changing(from = January, to = Later)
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
        assertEquals(parts.getValue("January"), parts.getValue("February"))
    }

    @Test
    fun `the same month's content changes at once`() {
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

        // when
        animate(to = Later, then = more)

        // then
        val change = frames.indexOfFirst { it.same(settled, 0 until it.height) }
            .let { at -> at + frames.drop(at).indexOfFirst { !it.same(settled, added) } }
        assertTrue("the row is added", change > 0)
        val adding = frames.after(change, 60)
        val shown = adding.ink(added) / rest.ink(added)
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

    // Checks that the list's [rows] turn into [rest]'s where they are, one month's fading out over the page
    // as the other's fade in over it, so that no color is drawn but between theirs and the page's. A tenth of
    // a second in they've come as far as what changes [beside] them, no frame taking them most of the way, and
    // within 300 ms they're as at rest.
    private fun List<BufferedImage>.assertRowsFadeInPlace(
        rest: BufferedImage,
        rows: IntRange,
        beside: IntRange = rows,
    ) {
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

    // The rows of the month's label.
    private fun labelRows(): IntRange = rowsChangedBy(January.copy(period = February, contentPeriod = February))

    // The rows from the first to the last that differ between January's Home and [state] at rest.
    private fun rowsChangedBy(state: HomeState): IntRange {
        val before = atRest(January)
        val after = atRest(state)
        val rows = (0 until before.height).filter { y -> !before.sameRow(after, y) }
        assertTrue("something changes", rows.isNotEmpty())
        return rows.first()..rows.last()
    }

    // [from], then [to], once the first frame is drawn; then [then], [after] that long.
    private fun animate(
        from: HomeState = January,
        to: HomeState,
        then: HomeState = to,
        after: Int = SettleMillis,
        listState: @Composable () -> LazyListState = { rememberLazyListState() },
    ) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) { Home(listState) { changing(from, to, then, after) } }
    }

    // [from] on the first frame, then [to] and [then], [after] that long: another month's name first, the
    // content of the one before still there, as it loads.
    @Composable
    private fun changing(from: HomeState, to: HomeState, then: HomeState = to, after: Int = SettleMillis): HomeState {
        var state by remember { mutableStateOf(from) }
        LaunchedEffect(Unit) {
            withFrameNanos {}
            if (to.period != from.period) {
                state = from.copy(period = to.period, contentPeriod = null)
                wait(LoadMillis)
            }
            state = to
            wait(after)
            state = then
        }
        return state
    }

    // A finger put down on the list and moved [by] px down, a frame for each fifth of the way, to stay there.
    private suspend fun View.pull(by: Float) {
        val down = SystemClock.uptimeMillis()
        for (step in 0..PullFrames) {
            val action = if (step == 0) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_MOVE
            val y = FingerY + by * step / PullFrames
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, width / 2f, y, 0)
            dispatchTouchEvent(event)
            event.recycle()
            withFrameNanos {}
        }
        withFrameNanos {}
    }

    private suspend fun wait(millis: Int) = repeat(millis / FrameMillis) { withFrameNanos {} }

    // [state] drawn as it rests, the frames taken so far dropped.
    private fun atRest(
        state: HomeState,
        listState: @Composable () -> LazyListState = { rememberLazyListState() },
    ): BufferedImage {
        paparazzi.snapshot { Home(listState) { state } }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    @Composable
    private fun Home(
        listState: @Composable () -> LazyListState = { rememberLazyListState() },
        state: @Composable () -> HomeState,
    ) {
        val context = LocalContext.current
        NivyPreview(theme = Theme.LIGHT, timeProvider = Today) {
            NivyMaterial3Preview {
                page = MaterialTheme.colorScheme.background.toArgb()
                CompositionLocalProvider(LocalContext provides remember(context) { AppActivity(context) }) {
                    HomeUi(uiState = state(), onEvent = {}, listState = listState())
                }
            }
        }
    }

    // The app's activity, without which Home leaves out its cards.
    private class AppActivity(base: Context) : ContextWrapper(base), RootScreen by mockk()

    // The last row anything is drawn on.
    private fun BufferedImage.lastInk(): Int =
        (height - 1 downTo 0).first { y -> (0 until width).any { x -> getRGB(x, y) != page } }

    // The most ink among [rows]: the color furthest from the page's.
    private fun BufferedImage.ink(rows: IntRange): Double =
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

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 900L

// How long another month's content takes to come, a month change to settle, which is done in about a fifth
// of a second, and another month to be picked before that, in ms.
private const val LoadMillis = 100
private const val SettleMillis = 500
private const val OvertakenMillis = 100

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

// Eight days of expenses, the last on [last].
private fun days(last: LocalDate) = (0L..7L).flatMap { ago ->
    val day = last.minusDays(ago)
    history(day, "Coffee", 3.8, id = day.toEpochDay())
}.toImmutableList()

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
private val Longer = January.copy(
    period = December,
    contentPeriod = December,
    stats = IncomeExpensePair(income = BigDecimal("1850"), expense = BigDecimal("1406.2")),
    history = (
        history(LocalDate.of(2022, 12, 30), "Groceries", 64.2, id = 3) +
            history(LocalDate.of(2022, 12, 28), "Cinema", 11.5, id = 4)
        ).toImmutableList(),
)

// The same account and month, with enough rows to scroll the header off the screen.
internal val ScrollableHome = January.copy(
    history = (24 downTo 17).flatMap { day ->
        history(LocalDate.of(2023, 1, day), "Coffee", 3.8, id = day.toLong())
    }.toImmutableList(),
)

// The row a page scrolled down starts at, and how far past its top, in px.
private const val ScrolledTo = 6
private const val ScrolledPast = 40

// Where a finger is put on the page, on its list, how far it pulls it down and in how many frames, and all of
// the search bar's slot, in px: the bar comes out as far, less what a finger moves before it's a pull.
private const val FingerY = 1_800f
private const val PartWay = 160f
private const val PullFrames = 5
private const val SearchSlot = 280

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
