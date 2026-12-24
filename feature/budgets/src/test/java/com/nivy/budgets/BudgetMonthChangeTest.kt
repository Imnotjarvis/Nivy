package com.nivy.budgets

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
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.firstChange
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.time.LocalDateTime

/**
 * Another month picked, the Budget tab keeps what it shows of the old one whole while the state
 * says it isn't, until the new month's content is all there; then the old month turns into the new
 * one where it is, later or earlier: what's the same in both never changes on the way. The same
 * month's content changes at once, its bars gliding, and the first month shows as it loads. Measured
 * on frames 20 ms apart, the state changing once the first frame is drawn.
 */
class BudgetMonthChangeTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `the tab waits for the month's content`() {
        // given
        val label = labelRows()
        val loading = November.copy(
            period = Later.period,
            contentPeriod = null,
            budgets = Later.budgets,
        )

        // when
        animate(to = loading)

        // then
        val old = frames.first()
        val below = label.last + 1 until old.height
        val changed = frames.indexOfFirst { !it.same(old, below) }
        assertTrue("under the month's selector, frame $changed isn't the first", changed < 0)
    }

    @Test
    fun `a later month takes the place of the one shown`() = takesTheMonthsPlace(Later)

    @Test
    fun `an earlier month takes its place the same way`() = takesTheMonthsPlace(Earlier)

    @Test
    fun `a month with buckets over its budgets takes the place of one without`() =
        takesTheMonthsPlace(Later.copy(split = SampleSplit))

    @Test
    fun `a new month's bars come in at their lengths`() {
        // given
        val label = labelRows()
        val rest = atRest(Later)

        // when
        animate(to = Later)

        // then
        val old = frames.first()
        val page = rest.getRGB(0, rest.height - 1)
        val bar = (label.last + 1 until rest.height).filter { y -> !old.same(rest, y..y) }.runs().first()
        val change = frames.firstChange(bar)
        assertTrue("the bars change", change > 0)
        val row = (bar.first + bar.last) / 2
        // Where the new month's fill goes on past the old one's.
        val more = old.fillEnd(row, page) + Subpixel until rest.fillEnd(row, page) - Subpixel
        val arriving = frames.after(change, 100)
        val color = arriving.getRGB(more.first, row)
        val evenly = more.all { x -> colorDistance(arriving.getRGB(x, row), color) <= Blending }
        assertTrue("100 ms in, all of it is as far in, from $more px", evenly)
        val still = colorDistance(color, old.getRGB(more.first, row))
        val left = colorDistance(color, rest.getRGB(more.first, row))
        assertTrue("100 ms in, it's on its way: $still from the old color, $left left", minOf(still, left) > Blending)
    }

    @Test
    fun `the same month's content changes where it is`() {
        // given
        val new = November.copy(budgets = spent(November, 12.5))
        val rest = atRest(new)

        // when
        animate(to = new)

        // then
        val old = frames.first()
        val change = frames.indexOfFirst { !it.same(old, 0 until it.height) }
        assertTrue("the content changes", change > 0)
        // What doesn't change stays as it is at every frame: the month isn't another one. The bars
        // glide to what's spent now, as bars do.
        val still = (0 until rest.height).filter { y -> old.same(rest, y..y) }.runs()
        assertTrue("what doesn't change stays as it is", frames.all { frame -> still.all { frame.same(old, it) } })
        assertTrue("300 ms in, the tab is drawn as at rest", frames.after(change, 300).same(rest, 0 until rest.height))
    }

    @Test
    fun `the first month shows as it loads`() {
        // given
        val rest = atRest(November)

        // when
        animate(from = Nothing, to = November)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the content changes", change > 0)
        assertTrue("the frame it changes in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
    }

    @Test
    fun `until a month is whole, the tab shows what's loaded so far`() {
        // given
        val loading = Nothing.copy(budgets = November.budgets)
        val rest = atRest(loading)

        // when
        animate(from = Nothing, to = loading)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the budgets show", change > 0)
        assertTrue("the frame they show in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
    }

    // November turns into [month] where it is, under the month's selector, whose dates change at once.
    private fun takesTheMonthsPlace(month: BudgetScreenState) {
        // given
        val label = labelRows(month.period)
        val rest = atRest(month)

        // when
        animate(to = month)

        // then
        assertTrue("the header stays as it was", frames.firstChange(0 until label.first) < 0)
        frames.assertTurnsInPlace(rest, rows = label.last + 1 until rest.height)
    }

    // The rows of the month's dates and selector, found where November's tab and the same tab under
    // [period] differ.
    private fun labelRows(period: TimePeriod? = Later.period): IntRange {
        val before = atRest(November)
        val after = atRest(November.copy(period = period, contentPeriod = period))
        val rows = (0 until before.height).filter { y -> !before.same(after, y..y) }
        assertTrue("the label changes", rows.isNotEmpty())
        return rows.first()..rows.last()
    }

    // [from], then [to], once the first frame is drawn.
    private fun animate(from: BudgetScreenState = November, to: BudgetScreenState) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            Tab {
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
    private fun atRest(state: BudgetScreenState): BufferedImage {
        paparazzi.snapshot { Tab { state } }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    @Composable
    private fun Tab(state: @Composable () -> BudgetScreenState) {
        NivyPreview(theme = Theme.LIGHT, timeProvider = Today) {
            UI(state = state())
        }
    }

    // Where the fill of the bar that [row] crosses the middle of ends: past its panel's edge, the bar
    // starts at the first color that isn't the panel's, and its fill goes on to the next one.
    private fun BufferedImage.fillEnd(row: Int, page: Int): Int {
        val panelStart = (0 until width).first { x -> getRGB(x, row) != page } + PanelEdge
        val panel = getRGB(panelStart, row)
        val probe = (panelStart until width).first { x -> colorDistance(getRGB(x, row), panel) > Blending } + FillProbe
        val fill = getRGB(probe, row)
        return (probe until width).first { x -> colorDistance(getRGB(x, row), fill) > Blending }
    }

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

// January 24, 2024, noon, in UTC: none of the months shown is the current one.
private val Today = FixedTimeProvider(LocalDateTime.of(2024, 1, 24, 12, 0))

// [state]'s budgets, each with [more] spent.
private fun spent(state: BudgetScreenState, more: Double) =
    state.budgets.map { it.copy(spentAmount = it.spentAmount + more) }.toImmutableList()

// The sample's month, without its buckets, the budgets' bars within the screen's height, and the
// months either side of it, each with its own dates and spending.
private val November = SampleBudgetState.copy(split = null)
private val Later = November.copy(
    period = TimePeriod(month = Month.fromMonthValue(12), year = 2026),
    contentPeriod = TimePeriod(month = Month.fromMonthValue(12), year = 2026),
    budgets = spent(November, 41.6),
)
private val Earlier = November.copy(
    period = TimePeriod(month = Month.fromMonthValue(10), year = 2026),
    contentPeriod = TimePeriod(month = Month.fromMonthValue(10), year = 2026),
    budgets = spent(November, -22.3),
)

// The tab before its first load has ended: no month, nothing in it.
private val Nothing = November.copy(
    period = null,
    contentPeriod = null,
    budgets = persistentListOf(),
)

// How far past a panel's edge, in px, its color is sampled, clear of its blending.
private const val PanelEdge = 14

// How far into a bar its fill is sampled, past its rounded corner, in px; how far a color may be
// from it to count as the fill, blended at its edge; and how far from the fill's end, in px, a color
// surely isn't blended.
private const val FillProbe = 60
private const val Blending = 6
private const val Subpixel = 2
