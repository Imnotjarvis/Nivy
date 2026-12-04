package com.nivy.reports.trends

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
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.wallet.NivyPreview
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * Another range picked, the Trends tab keeps what it shows under the range's selector whole while
 * the state's detail is still the old range's, until the new range's trends are loaded; then it
 * changes by a fade through, sliding the way the selector's fill went: a longer range comes in from
 * the end, a shorter one from the start. Another detail of the same range, a month marked and the
 * first trends change at once. Measured on frames 20 ms apart, the state changing once the first
 * frame is drawn.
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
    fun `a longer range comes in from the end`() {
        // given
        val rest = atRest(Year)

        // when
        animate(from = SixMonths, to = Year)

        // then
        val (start, atRest) = changing(rest)
        assertTrue("100 ms in, the new content lies toward the end: $start px, $atRest px at rest", start > atRest)
    }

    @Test
    fun `a shorter range comes from the start`() {
        // given
        val rest = atRest(SixMonths)

        // when
        animate(to = SixMonths)

        // then
        val (start, atRest) = changing(rest)
        assertTrue("100 ms in, the new content lies toward the start: $start px, $atRest px at rest", start < atRest)
    }

    @Test
    fun `the same range's trends change where they are`() {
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

    // What a range change has in common, checked against [rest]: the content under the selector fades
    // out and the new range's comes in to its place. Returns where the first rows under the selector
    // that change start on their middle row, 100 ms in and at rest.
    private fun changing(rest: BufferedImage): Pair<Int, Int> {
        val old = frames.first()
        val page = rest.getRGB(0, rest.height - 1)
        val part = old.belowSelector().filter { y -> !old.same(rest, y..y) }.runs().first()
        val change = frames.indexOfFirst { !it.same(old, part) }
        assertTrue("the content changes", change > 0)
        val fading = frames.after(change, 40).ink(part, page) / old.ink(part, page)
        assertTrue("40 ms in, the old range's content is fading: %.2f".format(fading), fading in Partly)
        val arriving = frames.after(change, 100)
        val coming = arriving.ink(part, page) / rest.ink(part, page)
        assertTrue("100 ms in, the new range's content is coming in: %.2f".format(coming), coming in Partly)
        val done = frames.after(change, 360)
        assertTrue("360 ms in, the new range is drawn as at rest", done.same(rest, 0 until rest.height))
        val middle = (part.first + part.last) / 2
        return arriving.start(middle, page) to rest.start(middle, page)
    }

    // [from], then [to], once the first frame is drawn.
    private fun animate(from: TrendsState = Year, to: TrendsState) {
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
    private fun atRest(state: TrendsState): BufferedImage {
        paparazzi.snapshot { Tab { state } }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    @Composable
    private fun Tab(state: @Composable () -> TrendsState) {
        NivyPreview(theme = Theme.LIGHT, timeProvider = TrendsSample.November9) {
            tray = MaterialTheme.colorScheme.surfaceVariant.toArgb()
            TrendsUi(state = state(), onEvent = {})
        }
    }

    // The rows under the range's selector: after the first run of rows below the header with the
    // track's color in them.
    private fun BufferedImage.belowSelector(): IntRange {
        val rows = (px(HeaderBottom) until height).filter { y -> (0 until width).any { x -> getRGB(x, y) == tray } }
        return rows.runs().first().last + 1 until height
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

    private fun px(dp: Double) = (dp * PxPerDp).toInt()
}

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 800L

// The sample's year, July marked; and its last six months as the 6 months' range has them.
private val Year = TrendsSample.State
private val SixMonths = Year.copy(range = TrendsRange.SixMonths, detail = Year.detail!!.last(TrendsRange.SixMonths))

// The detail's last months, as many as [range] has, with what's drawn month by month.
private fun TrendsDetail.last(range: TrendsRange): TrendsDetail {
    val count = requireNotNull(range.months)
    return copy(
        range = range,
        months = months.takeLast(count).toImmutableList(),
        accounts = accounts.map { it.copy(values = it.values.takeLast(count).toImmutableList()) }.toImmutableList(),
        categories = categories.map { it.copy(values = it.values.takeLast(count).toImmutableList()) }
            .toImmutableList(),
        adjustedNetWorth = adjustedNetWorth?.takeLast(count)?.toImmutableList(),
    )
}

// What the net worth is up by, loaded again; another month marked.
private const val Raise = 100.0
private const val Marked = 3

// Where the header ends, in dp: below it, the selector's track is the first thing drawn.
private const val HeaderBottom = 68.0

// How much of the ink counts as part of it.
private val Partly = 0.05..0.95
