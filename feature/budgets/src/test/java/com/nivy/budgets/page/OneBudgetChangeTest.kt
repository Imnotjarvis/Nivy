package com.nivy.budgets.page

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.assertTurnsInPlace
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.firstChange
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.ui.testing.sameRow
import com.nivy.wallet.ui.component.Breakdown
import com.nivy.wallet.ui.previewCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * A budget's page keeps what it shows of a month until another's content is there; then the one turns
 * into the other where it is, the toggle with it, its expenses coming and going at their places, neither
 * sliding nor leaving the page blank. The other split picked, only its rows do, and what's under them where
 * that moves. The first content takes its place at once.
 * Measured on frames 20 ms apart, the state changing once the page has been drawn.
 */
class OneBudgetChangeTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `the page waits for the month's content`() {
        // when
        animate(from = loadedPage(), to = loadedPage(period = month(10)).copy(content = null))

        // then
        assertTrue("the month's name changes", frames.firstChange(0 until px(BarBottom)) > 0)
        assertTrue("under it, nothing does", frames.firstChange(px(BarBottom) until frames[0].height) < 0)
    }

    @Test
    fun `another month takes the place of the one shown`() {
        // given
        val new = loadedPage(period = month(10))
        val rest = atRest(new)

        // when
        animate(from = loadedPage(), to = new)

        // then: under the month's bar, whose name changes at once
        frames.assertTurnsInPlace(rest, rows = px(BarBottom) until rest.height)
    }

    @Test
    fun `under a taller month, the toggle turns into itself where the other month has it`() {
        listOf(11 to 10, 10 to 11).forEach { (from, to) ->
            // given: what's over it says more of the month that's running
            val new = loadedPage(PaidFromTwoEach, period = month(to))
            val rest = atRest(new)

            // when
            animate(from = loadedPage(PaidFromTwoEach, period = month(from)), to = new)

            // then
            assertNotEquals("the toggle has another place", frames.first().toggle(), rest.toggle())
            frames.assertTurnsInPlace(rest, rows = px(BarBottom) until rest.height)
            frames.clear()
        }
    }

    @Test
    fun `under a month as tall, the toggle stays as it was`() {
        // given
        val new = loadedPage(PaidFromTwoEach, period = month(9))
        val rest = atRest(new)

        // when
        animate(from = loadedPage(PaidFromTwoEach, period = month(10)), to = new)

        // then
        assertEquals("the toggle has the same place", frames.first().toggle(), rest.toggle())
        frames.assertTurnsInPlace(rest, rows = px(BarBottom) until rest.height)
    }

    @Test
    fun `another split takes the rows' place, all over them staying`() {
        // given
        val new = loadedPage(PaidFromTwo, breakdown = Breakdown.Accounts)
        val rest = atRest(new)

        // when
        animate(from = loadedPage(PaidFromTwo), to = new)

        // then
        val toggle = frames.first().toggle()
        assertTrue("what's over the toggle stays as it was", frames.firstChange(0 until toggle.first) < 0)
        frames.assertTurnsInPlace(rest, rows = toggle.last + 1 until rest.height)
    }

    @Test
    fun `under a split with fewer rows, the expenses turn into themselves where they end up`() {
        // given: six categories, paid from two accounts, with the expenses in view under them
        val new = loadedPage(Six, budget = AllSpending, breakdown = Breakdown.Accounts, categories = SixCategories)
        val rest = atRest(new, firstItem = Toggle)

        // when
        animate(from = new.copy(breakdown = Breakdown.Categories), to = new, firstItem = Toggle)

        // then
        frames.assertComeAndGo(rest, rows = px(HeaderBottom) until rest.height)
    }

    @Test
    fun `next to a month with nothing spent, the toggle comes and goes with the rows it splits`() {
        listOf(11 to 12, 12 to 11).forEach { (from, to) ->
            // given
            val new = loadedPage(PaidFromTwo, period = month(to))
            val rest = atRest(new)

            // when
            animate(from = loadedPage(PaidFromTwo, period = month(from)), to = new)

            // then
            val toggle = (if (from == 11) frames.first() else rest).toggle()
            frames.assertTurnsInPlace(rest, rows = px(BarBottom) until toggle.first)
            frames.assertComeAndGo(rest, rows = toggle.first until rest.height)
            frames.clear()
        }
    }

    @Test
    fun `scrolled down, the total in the header turns into the other month's`() {
        // given
        val new = loadedPage(ManyDays, period = month(10))
        val rest = atRest(new, firstItem = Expenses)

        // when
        animate(from = loadedPage(ManyDays, period = month(9)), to = new, firstItem = Expenses)

        // then
        frames.assertTurnsInPlace(rest, rows = 0 until px(HeaderBottom))
    }

    @Test
    fun `another month's expenses come and go where they are`() {
        // given
        val new = loadedPage(ManyDays, period = month(10))
        val rest = atRest(new, firstItem = Expenses)

        // when
        animate(from = loadedPage(ManyDays, period = month(9)), to = new, firstItem = Expenses)

        // then
        frames.assertComeAndGo(rest, rows = px(HeaderBottom) until rest.height)
    }

    @Test
    fun `the first content takes its place at once, its expenses too`() {
        // given: the only month there is, so that its expenses are in view
        val new = loadedPage(listOf(spent("2026-11-03", 66.0, EatingOut, "Sushi")))
        val rest = atRest(new)

        // when
        animate(from = new.copy(content = null), to = new)

        // then
        val change = frames.firstChange(0 until rest.height)
        assertTrue("the content comes", change > 0)
        val left = (0 until rest.height).firstOrNull { y -> !frames[change].sameRow(rest, y) }
        assertTrue("the frame it comes in is drawn as at rest, but for row $left", left == null)
    }

    // [from], then [to], once it has been drawn, the list starting at its [firstItem].
    private fun animate(from: BudgetPageState, to: BudgetPageState, firstItem: Int = 0) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            Page(firstItem) {
                var state by remember { mutableStateOf(from) }
                LaunchedEffect(Unit) {
                    // How the expenses go is as they were last drawn, and the first content's hold still.
                    repeat(DrawnFrames) { withFrameNanos {} }
                    state = to
                }
                state
            }
        }
    }

    // [state] drawn as it rests, the frames taken so far dropped.
    private fun atRest(state: BudgetPageState, firstItem: Int = 0): BufferedImage {
        paparazzi.snapshot { Page(firstItem) { state } }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    @Composable
    private fun Page(firstItem: Int, state: @Composable () -> BudgetPageState) = OnNovember12 {
        UI(state = state(), listState = rememberLazyListState(initialFirstVisibleItemIndex = firstItem))
    }

    // Checks that on [rows] what goes and what comes are drawn over the page where they are, one as the other,
    // to [rest]: nothing slides, is there or gone at once, or leaves them blank.
    private fun List<BufferedImage>.assertComeAndGo(rest: BufferedImage, rows: IntRange) {
        val old = first()
        val change = firstChange(rows)
        assertTrue("something changes", change > 0)
        val most = old.ink(rows)
        forEachIndexed { i, frame ->
            val slid = frame.strayFrom(old, rest, rows)
            assertTrue("frame $i draws $slid pixels where neither has them", slid == 0)
            val shown = frame.ink(rows) / most
            assertTrue("frame $i isn't blank: %.2f".format(shown), shown > NotBlank)
        }
        val jumped = this[change].goneFarFrom(old, rest, rows)
        assertTrue("$jumped pixels are far on their way in the first frame", jumped == 0)
        val midway = after(change, 100)
        assertTrue("100 ms in, it's on its way", rows.any { y -> !midway.sameRow(old, y) })
        assertTrue("100 ms in, it isn't all there", rows.any { y -> !midway.sameRow(rest, y) })
        val done = after(change, 300)
        val left = rows.firstOrNull { y -> !done.sameRow(rest, y) }
        assertTrue("300 ms in, it's drawn as at rest, but for row $left", left == null)
    }

    // The rows of the toggle: the second block under the month's bar, after the months' panel.
    private fun BufferedImage.toggle(): IntRange =
        (px(BarBottom) until height).filter { y -> getRGB(px(BlockInset), y) != page() }.runs()
            .filter { it.last - it.first >= px(MinBlock) }[1]

    // The most ink among [rows]: the color furthest from the page's.
    private fun BufferedImage.ink(rows: IntRange): Double {
        val page = page()
        return rows.maxOf { y -> (0 until width).maxOf { x -> colorDistance(getRGB(x, y), page) } }.toDouble()
    }

    // The page's own color, at its very edge.
    private fun BufferedImage.page() = getRGB(0, height - 1)

    // How many pixels of these [rows] are none of the colors between the page's, [old]'s and [rest]'s there.
    private fun BufferedImage.strayFrom(old: BufferedImage, rest: BufferedImage, rows: IntRange): Int {
        val page = page()
        return rows.sumOf { y ->
            (0 until width).count { x ->
                val pixel = getRGB(x, y)
                val from = old.getRGB(x, y)
                val to = rest.getRGB(x, y)
                Channels.any { shift ->
                    val ends = intArrayOf(page.channel(shift), from.channel(shift), to.channel(shift))
                    pixel.channel(shift) !in ends.min() - Rounding..ends.max() + Rounding
                }
            }
        }
    }

    // How many pixels of these [rows] have gone more than a quarter of the way from [old]'s color, to [rest]'s
    // or the page's.
    private fun BufferedImage.goneFarFrom(old: BufferedImage, rest: BufferedImage, rows: IntRange): Int {
        val page = page()
        return rows.sumOf { y ->
            (0 until width).count { x ->
                val from = old.getRGB(x, y)
                val way = maxOf(colorDistance(rest.getRGB(x, y), from), colorDistance(page, from))
                colorDistance(getRGB(x, y), from) > way / 4 + Channels.size * Rounding
            }
        }
    }

    private fun Int.channel(shift: Int) = this shr shift and 0xFF

    // The frame [millis] after the one at [index].
    private fun List<BufferedImage>.after(index: Int, millis: Int) =
        this[(index - 1 + millis / FrameMillis).coerceAtMost(lastIndex)]

    private fun px(dp: Double) = (dp * PxPerDp).toInt()
}

// 20 ms a frame, over most of a second, the first ones of the page as it was.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 800L
private const val DrawnFrames = 3

// Ten days of September with groceries, and ten of October with dinners: more than a screen each.
private val ManyDays = (1..10).flatMap { day ->
    listOf(
        spent("2026-09-%02d".format(day), 10.0 + day, Groceries, "Supermarket $day"),
        spent("2026-10-%02d".format(day), 20.0 + day, EatingOut, "Dinner $day"),
    )
}

// October's groceries paid from the card and its dinner in cash, as November's; September's alike.
private val PaidFromTwoEach = PaidFromTwo + listOf(
    spent("2026-09-17", 41.0, EatingOut, "Dinner", account = Cash),
    spent("2026-10-17", 130.0, EatingOut, "Dinner", account = Cash),
)

// Six categories' expenses in November, on a day each, half of them paid in cash, and a budget for them all.
private val SixCategories = listOf(Groceries, EatingOut) +
    listOf("Coffee", "Market", "Fish", "Bakery").map { previewCategory(it, Palette.Blue, "house") }
private val Six = SixCategories.mapIndexed { i, category ->
    spent("2026-11-0${i + 1}", 20.0 + 9 * i, category, "Shop $i", account = if (i % 2 == 0) Card else Cash)
}
private val AllSpending = foodBudget().copy(categories = emptyList())

// Where in the list the toggle is, after the header, the month's bar, the total and the months, and where
// its expenses start, after what the toggle splits.
private const val Toggle = 4
private const val Expenses = 6

// Where the header ends, in dp, and where the month's bar under it does; how far in from the screen's
// start to look for the panels and the toggle, which start 16 dp in, the page's text 24 dp in, and how
// tall a run of rows they are at least, the budget's own bar less.
private const val HeaderBottom = 68.0
private const val BarBottom = HeaderBottom + 64.0
private const val BlockInset = 20.0
private const val MinBlock = 24.0

// Where a pixel's channels are, and how far one drawn over another can be off by rounding, in levels.
private val Channels = listOf(16, 8, 0)
private const val Rounding = 4

// How much of the ink is left at least as one text goes and another comes: at half in, half of each.
private const val NotBlank = 0.4
