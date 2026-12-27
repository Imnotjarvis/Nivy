package com.nivy.reports.trends

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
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
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.assertTurnsInPlace
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.firstChange
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.wallet.NivyPreview
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * Another range picked, the Trends tab keeps what it shows under the range's selector whole while
 * the state's detail is still the old range's, until the new range's trends are loaded; then they
 * turn into the new ones where they are, at the page's top and further down it alike, the title and
 * Reports staying. What's the same in both never changes on the way. Another detail of the same
 * range, a month marked and the first trends change at once. Measured on frames 20 ms apart, the
 * state changing once the first frame is drawn.
 */
class TrendsRangeChangeTest {
    private val frames = mutableListOf<BufferedImage>()
    private var tray = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `the tab waits for the range's trends`() {
        // given
        val loading = Year.copy(range = TrendsRange.SixMonths)

        // when
        animate(to = loading)

        // then
        val old = frames.first()
        val below = old.belowSelector()
        val changed = frames.indexOfFirst { !it.same(old, below) }
        assertTrue("under the range's selector, frame $changed isn't the first", changed < 0)
    }

    @Test
    fun `a longer range's trends take the place of those shown`() = turnsInPlace(from = SixMonths, to = Year)

    @Test
    fun `a shorter range's trends take the place of those shown`() = turnsInPlace(from = Year, to = SixMonths)

    @Test
    fun `so do those further down the page`() {
        // The same panel on each page, which stays where it is as what's over the screen gets a line less or more.
        turnsInPlace(from = Year, to = SixMonths, scrolled = Accounts, scrolledTo = Accounts - PricesLine)
        turnsInPlace(from = SixMonths, to = Year, scrolled = Accounts - PricesLine, scrolledTo = Accounts)
    }

    @Test
    fun `what only one of the ranges has comes and goes in place`() {
        turnsWithOrWithoutRate(from = SixMonths, to = NoIncome)
        turnsWithOrWithoutRate(from = NoIncome, to = SixMonths)
    }

    @Test
    fun `at the top of the screen it goes in place too, with what's under it`() {
        // given: the savings rate cut by the screen's top, where what comes after it takes its place
        val rest = atRest(NoIncome, scrolled = RateAtTop)

        // when
        animate(from = SixMonths, to = NoIncome, scrolled = RateAtTop)

        // then
        frames.assertGoesInStep(rest, rows = 0 until rest.height)
    }

    @Test
    fun `a range picked as another comes in goes on from there`() {
        // given
        val rest = atRest(Year)

        // when: back to the range it was, 100 ms after another is picked
        animate(to = SixMonths, then = Year)

        // then
        val old = frames.first()
        val rows = old.belowSelector()
        val shown = frames.drop(1).map { it.differing(old, rows) }
        assertTrue("the other range comes in", shown.max() > 0)
        val steps = shown.zipWithNext { before, after -> after - before }
        assertTrue("it never jumps: $shown", steps.max() < shown.max() / 2)
        assertTrue("it ends as it was", frames.last().same(rest, rows))
    }

    @Test
    fun `scrolled away as another range comes in, and back, the page is that range's`() {
        // given
        val rest = atRest(SixMonths)
        val list = LazyListState()

        // when: to its end and back, 100 ms each
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            Tab(list) {
                var state by remember { mutableStateOf(Year) }
                LaunchedEffect(Unit) {
                    withFrameNanos {}
                    state = SixMonths
                    repeat(OvertakenMillis / FrameMillis) { withFrameNanos {} }
                    list.requestScrollToItem(list.layoutInfo.totalItemsCount - 1)
                    repeat(OvertakenMillis / FrameMillis) { withFrameNanos {} }
                    list.requestScrollToItem(0)
                }
                state
            }
        }

        // then
        assertTrue("it's drawn as at rest", frames.last().same(rest, 0 until rest.height))
    }

    @Test
    fun `the same range's trends change at once`() {
        // given
        val months = Year.detail!!.months
        val last = months.last()
        val reloaded = Year.detail.copy(
            months = (months.dropLast(1) + last.copy(netWorth = last.netWorth + Raise)).toImmutableList(),
        )
        val new = Year.copy(detail = reloaded)

        // then
        changesAtOnce(to = new)
    }

    @Test
    fun `a month marked shows at once`() {
        changesAtOnce(to = Year.copy(selectedIndex = Marked))
    }

    @Test
    fun `the first trends show at once`() {
        changesAtOnce(from = Year.copy(detail = null), to = Year)
    }

    // From [from] to [to]: the frame the page changes in is [to] drawn as at rest.
    private fun changesAtOnce(from: TrendsState = Year, to: TrendsState) {
        // given
        val rest = atRest(to)

        // when
        animate(from = from, to = to)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the content changes", change > 0)
        assertTrue("the frame it changes in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
    }

    // From [from] to another range's [to], the page [scrolled] down, in dp, and [scrolledTo] once it's [to]'s:
    // what's under the selector turns into it where it is, what's over it staying.
    private fun turnsInPlace(from: TrendsState, to: TrendsState, scrolled: Int = 0, scrolledTo: Int = scrolled) {
        // given
        val rest = atRest(to, scrolledTo)

        // when
        animate(from, to, scrolled = scrolled)

        // then
        val below = if (scrolled == 0) frames.first().belowSelector() else 0 until rest.height
        if (scrolled == 0) assertTrue("the title stays as it was", frames.firstChange(0 until px(HeaderBottom)) < 0)
        frames.assertTurnsInPlace(rest, rows = below)
        frames.clear()
    }

    // From [from] to [to], one with the share of the income saved and one without: the panels over it turn in
    // place; from it on, where one block comes over another, all of it goes from the old to the new in step.
    private fun turnsWithOrWithoutRate(from: TrendsState, to: TrendsState) {
        // given
        val rest = atRest(to, scrolled = SavingsRate)

        // when
        animate(from, to, scrolled = SavingsRate)

        // then
        val over = 0 until px(RateTop)
        val rows = over.last + 1 until rest.height
        frames.assertTurnsInPlace(rest, rows = over)
        frames.assertGoesInStep(rest, rows)
        assertEquals("it changes with the panels over it", frames.firstChange(over), frames.firstChange(rows))
        frames.clear()
    }

    // Checks that these frames go from the first to [rest] on [rows], where one block comes over another:
    // nothing goes at once, and from there it only comes nearer.
    private fun List<BufferedImage>.assertGoesInStep(rest: BufferedImage, rows: IntRange) {
        val old = first()
        val change = firstChange(rows)
        val jump = this[change].furthest(old, rows)
        assertTrue("nothing goes at once: a pixel changes by $jump at first", jump < Jump)
        val left = drop(change).map { it.differing(rest, rows).toDouble() / old.differing(rest, rows) }
        assertTrue("it only comes nearer: $left", left.zipWithNext().all { (before, after) -> after <= before })
        assertTrue("100 ms in, it's on its way: $left", left[MidwayMillis / FrameMillis - 1] in Partly)
        assertTrue("300 ms in, it's drawn as at rest", this[change - 1 + MostMillis / FrameMillis].same(rest, rows))
    }

    // [from], then [to], once the first frame is drawn, then [then], 100 ms after, the page [scrolled]
    // down, in dp.
    private fun animate(from: TrendsState = Year, to: TrendsState, then: TrendsState = to, scrolled: Int = 0) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            Tab(scrolled) {
                var state by remember { mutableStateOf(from) }
                LaunchedEffect(Unit) {
                    withFrameNanos {}
                    state = to
                    repeat(OvertakenMillis / FrameMillis) { withFrameNanos {} }
                    state = then
                }
                state
            }
        }
    }

    // [state] drawn as it rests, the page [scrolled] down, in dp, the frames taken so far dropped.
    private fun atRest(state: TrendsState, scrolled: Int = 0): BufferedImage {
        paparazzi.snapshot { Tab(scrolled) { state } }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    @Composable
    private fun Tab(scrolled: Int, state: @Composable () -> TrendsState) =
        Tab(rememberLazyListState(0, px(scrolled.toDouble())), state)

    @Composable
    private fun Tab(list: LazyListState, state: @Composable () -> TrendsState) {
        NivyPreview(theme = Theme.LIGHT, timeProvider = TrendsSample.November9) {
            tray = MaterialTheme.colorScheme.surfaceVariant.toArgb()
            TrendsUi(state = state(), onEvent = {}, listState = list)
        }
    }

    // The rows under the range's selector: after the first run of rows below the header with the
    // track's color in them.
    private fun BufferedImage.belowSelector(): IntRange {
        val rows = (px(HeaderBottom) until height).filter { y -> (0 until width).any { x -> getRGB(x, y) == tray } }
        return rows.runs().first().last + 1 until height
    }

    // How far these [rows] are from [other]'s, over the pixels that differ by more than rounding.
    private fun BufferedImage.differing(other: BufferedImage, rows: IntRange): Int = rows.sumOf { y ->
        (0 until width).sumOf { x -> colorDistance(getRGB(x, y), other.getRGB(x, y)).takeIf { it > Rounding } ?: 0 }
    }

    // How far the pixel of these [rows] furthest from its color in [other] is from it.
    private fun BufferedImage.furthest(other: BufferedImage, rows: IntRange): Int = rows.maxOf { y ->
        (0 until width).maxOf { x -> colorDistance(getRGB(x, y), other.getRGB(x, y)) }
    }

    // Whether this frame's [rows] are [other]'s, pixel for pixel.
    private fun BufferedImage.same(other: BufferedImage, rows: IntRange): Boolean {
        val height = rows.last - rows.first + 1
        return getRGB(0, rows.first, width, height, null, 0, width)
            .contentEquals(other.getRGB(0, rows.first, width, height, null, 0, width))
    }

    private fun px(dp: Double) = (dp * PxPerDp).toInt()
}

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 800L

// How long after a range is picked another is, before the first is all in.
private const val OvertakenMillis = 100

// The sample's year, July marked; and its last six months as the 6 months' range has them.
private val Year = TrendsSample.State
private val SixMonths = Year.over(TrendsRange.SixMonths)

// Three months without income, whose savings rate there's none of.
private val NoIncome = SixMonths.copy(
    range = TrendsRange.ThreeMonths,
    detail = SixMonths.detail!!.let { detail ->
        detail.copy(
            range = TrendsRange.ThreeMonths,
            months = detail.months.map { it.copy(income = 0.0) }.toImmutableList(),
        )
    },
)

// What the net worth is up by, loaded again; another month marked.
private const val Raise = 100.0
private const val Marked = 3

// Where the header ends, in dp: below it, the selector's track is the first thing drawn.
private const val HeaderBottom = 68.0

// How far down, in dp, the page is scrolled to what each account holds, and to the share of the income saved,
// which starts this far down the screen then; and until the screen's top cuts its panel.
private const val Accounts = 1_584
private const val SavingsRate = 2_024
private const val RateTop = 396.0
private const val RateAtTop = 2_504

// The line over a year's panels, in dp, with the space over it, that says which month's prices it's at.
private const val PricesLine = 28

// A change is on its way this long after it starts, and over by then.
private const val MidwayMillis = 100
private const val MostMillis = 300
private val Partly = 0.05..0.95

// What a pixel's channels together change by as what's drawn there goes at once: a text's on its panel is
// near three times this.
private const val Jump = 250

// How far a color made of two shares can be from them, its channels together.
private const val Rounding = 6
