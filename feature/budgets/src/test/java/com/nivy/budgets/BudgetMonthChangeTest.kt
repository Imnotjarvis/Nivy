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
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.time.Instant
import java.time.LocalDateTime
import kotlin.math.abs

/**
 * Another month picked, the Budget tab keeps what it shows of the old one whole while the state
 * says it isn't, until the new month's content is all there; then the budgets change by a fade
 * through, sliding the way time goes: a later month comes in from the end, an
 * earlier one from the start. The same month's content changes where it is, and the first month
 * shows as it loads. Measured on frames 20 ms apart, the state changing once the first frame is
 * drawn.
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
            timeRange = Later.timeRange,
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
        val change = frames.indexOfFirst { !it.same(old, bar) }
        assertTrue("the bars change", change > 0)
        val row = (bar.first + bar.last) / 2
        val arriving = frames.after(change, 100).fillLength(row, page)
        val atRest = rest.fillLength(row, page)
        assertTrue(
            "100 ms in, the bar's fill is as long as at rest: $arriving px, $atRest px at rest",
            abs(arriving - atRest) <= Subpixel,
        )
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
        // What doesn't change stays as it is at every frame: the month doesn't fade through. The bars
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

    // What a month change has in common, checked against [rest], [label] the month's dates and
    // selector: the bars fade out and the new month comes in to its place. Returns where the first
    // bar that changes starts on its middle row, 100 ms in and at rest.
    private fun changing(rest: BufferedImage, label: IntRange): Pair<Int, Int> {
        val old = frames.first()
        val page = rest.getRGB(0, rest.height - 1)
        val bar = (label.last + 1 until rest.height).filter { y -> !old.same(rest, y..y) }.runs().first()
        val change = frames.indexOfFirst { !it.same(old, bar) }
        assertTrue("the bars change", change > 0)
        val fading = frames.after(change, 40).ink(bar, page) / old.ink(bar, page)
        assertTrue("40 ms in, the old month's bars are fading: %.2f".format(fading), fading in Partly)
        val arriving = frames.after(change, 100)
        val coming = arriving.ink(bar, page) / rest.ink(bar, page)
        assertTrue("100 ms in, the new month's bars are coming in: %.2f".format(coming), coming in Partly)
        val done = frames.after(change, 360)
        assertTrue("360 ms in, the new month is drawn as at rest", done.same(rest, 0 until rest.height))
        val middle = (bar.first + bar.last) / 2
        return arriving.start(middle, page) to rest.start(middle, page)
    }

    // The rows of the month's dates and selector, found where November's tab and the same tab under
    // December differ.
    private fun labelRows(): IntRange {
        val before = atRest(November)
        val after = atRest(
            November.copy(period = Later.period, contentPeriod = Later.period, timeRange = Later.timeRange)
        )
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

    // The most ink among [rows]: the color furthest from the [page]'s.
    private fun BufferedImage.ink(rows: IntRange, page: Int): Double =
        rows.maxOf { y -> (0 until width).maxOf { x -> colorDistance(getRGB(x, y), page) } }.toDouble()

    // How long the fill of the bar that [row] crosses the middle of is, from where the bar starts in
    // its panel: past the panel's edge, the first color that isn't the panel's.
    private fun BufferedImage.fillLength(row: Int, page: Int): Int {
        val panelStart = start(row, page) + PanelEdge
        val panel = getRGB(panelStart, row)
        val start = (panelStart until width).first { x -> colorDistance(getRGB(x, row), panel) > Blending }
        val fill = getRGB(start + FillProbe, row)
        return (start + FillProbe until width).first { x -> colorDistance(getRGB(x, row), fill) > Blending } - start
    }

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
    timeRange = FromToTimeRange(
        from = Instant.parse("2026-12-01T00:00:00Z"),
        to = Instant.parse("2026-12-31T23:59:59Z"),
    ),
    budgets = spent(November, 41.6),
)
private val Earlier = November.copy(
    period = TimePeriod(month = Month.fromMonthValue(10), year = 2026),
    contentPeriod = TimePeriod(month = Month.fromMonthValue(10), year = 2026),
    timeRange = FromToTimeRange(
        from = Instant.parse("2026-10-01T00:00:00Z"),
        to = Instant.parse("2026-10-31T23:59:59Z"),
    ),
    budgets = spent(November, -22.3),
)

// The tab before its first load has ended: no month, nothing in it.
private val Nothing = November.copy(
    period = null,
    contentPeriod = null,
    timeRange = null,
    budgets = persistentListOf(),
)

// How far past a panel's edge, in px, its color is sampled, clear of its blending.
private const val PanelEdge = 14

// How far into a bar its fill is sampled, past its rounded corner, in px; how far a color may be
// from it to count as the fill, blended at its edge; and how far, in px, the slide may shift its
// start and end apart.
private const val FillProbe = 60
private const val Blending = 6
private const val Subpixel = 2

// How much of the ink counts as part of it.
private val Partly = 0.05..0.95
