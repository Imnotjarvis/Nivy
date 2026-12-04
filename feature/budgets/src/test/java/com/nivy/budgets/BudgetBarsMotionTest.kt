package com.nivy.budgets

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.design.system.colors.readableOn
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.wallet.NivyPreview
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.time.LocalDateTime

/**
 * The same month loading again with more spent or saved, the Budget tab's bars glide to their new
 * length, the text the fill reaches recolored as it passes; what depends on the side of the amount
 * a budget is on, as its fill's color, changes at once. Measured on frames 20 ms apart, the state
 * changing once the first frame is drawn.
 */
class BudgetBarsMotionTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `a budget's bar glides to what's spent now`() {
        // given
        val old = atRest(November)
        val new = November.withGroceries(spent = 390.0)
        val rest = atRest(new)

        // when
        animate(from = November, to = new)

        // then
        gliding(old, rest)
    }

    @Test
    fun `the text the fill reaches is recolored as the fill passes`() {
        // given
        val from = November.withGroceries(spent = 40.0)
        val to = November.withGroceries(spent = 390.0)
        val old = atRest(from)
        val rest = atRest(to)

        // when
        animate(from = from, to = to)

        // then
        val bar = changedBar(old, rest)
        val text = bar.first + BarPadding until bar.last - BarPadding
        val fill = rest.getRGB(rest.barStart(bar) + FillProbe, rest.padRow(bar))
        val background = old.getRGB(old.width - old.barStart(bar) - FillProbe, old.padRow(bar))
        val onFill = readableOn(Color(fill)).toArgb()
        // The frames where the fill's end lies inside a text: ink on both sides of it.
        val passing = frames.mapNotNull { frame ->
            val end = frame.fillEnd(bar) ?: return@mapNotNull null
            val under = frame.furthest(end - Window until end - Edge, text, fill)
            val beyond = frame.furthest(end + Edge until end + Window, text, background)
            Triple(end, under, beyond).takeIf {
                end - Window > old.fillEnd(bar)!! &&
                    colorDistance(under, fill) > Ink && colorDistance(beyond, background) > Ink
            }
        }
        assertTrue("there is a frame where the fill's end lies inside a text", passing.isNotEmpty())
        for ((end, under, beyond) in passing) {
            assertTrue(
                "at $end px, the text under the fill is in the color that reads on it",
                colorDistance(under, onFill) <= Tolerance,
            )
            assertTrue(
                "at $end px, the text beyond the fill keeps its own color",
                colorDistance(beyond, onFill) > Ink,
            )
        }
    }

    @Test
    fun `the savings goal's bar glides`() {
        // given
        val old = atRest(November)
        val new = November.copy(savings = November.savings.copy(saved = 450.0))
        val rest = atRest(new)

        // when
        animate(from = November, to = new)

        // then
        gliding(old, rest)
    }

    @Test
    fun `a budget over its amount turns at once`() {
        // given
        val old = atRest(November)
        val new = November.withGroceries(spent = 450.0)
        val rest = atRest(new)

        // when
        animate(from = November, to = new)

        // then
        val bar = changedBar(old, rest)
        val change = frames.indexOfFirst { !it.same(frames.first(), bar) }
        assertTrue("the bar changes", change > 0)
        val frame = frames[change]
        assertEquals(
            "in the frame of the change, the fill is the exceeded one",
            rest.getRGB(rest.barStart(bar) + FillProbe, rest.padRow(bar)),
            frame.getRGB(frame.barStart(bar) + FillProbe, frame.padRow(bar)),
        )
    }

    @Test
    fun `a budget deleted, the ones under it keep their own bars`() {
        // given
        val new = November.copy(budgets = November.budgets.drop(1).toImmutableList())
        val rest = atRest(new)

        // when
        animate(from = November, to = new)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first(), 0 until it.height) }
        assertTrue("the budget goes", change > 0)
        assertTrue("the frame it goes in is drawn as at rest", frames[change].same(rest, 0 until rest.height))
    }

    // What a bar gliding has in common, from [old] to [rest]: 100 ms after the change its fill ends
    // between its old place and its new one, and 300 ms after it's drawn as at rest.
    private fun gliding(old: BufferedImage, rest: BufferedImage) {
        val bar = changedBar(old, rest)
        val change = frames.indexOfFirst { !it.same(frames.first(), bar) }
        assertTrue("the bar changes", change > 0)
        val from = old.fillEnd(bar)!!
        val to = rest.fillEnd(bar)!!
        val at = frames.after(change, 100).fillEnd(bar)!!
        val between = minOf(from, to) + 1 until maxOf(from, to)
        assertTrue("100 ms in, the fill ends between $from px and $to px: $at px", at in between)
        assertTrue("300 ms in, the bar is drawn as at rest", frames.after(change, 300).same(rest, 0 until rest.height))
    }

    // The rows of the first bar drawn otherwise in [old] and [new].
    private fun changedBar(old: BufferedImage, new: BufferedImage): IntRange =
        (0 until new.height).filter { y -> !old.same(new, y..y) }.runs().first()

    // [from], then [to], once the first frame is drawn.
    private fun animate(from: BudgetScreenState, to: BudgetScreenState) {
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

    // A row in the bar's top padding, where nothing but the fill and the background are drawn.
    private fun BufferedImage.padRow(bar: IntRange) = bar.first + BarPadding / 2

    // Where the bar starts on its padding row.
    private fun BufferedImage.barStart(bar: IntRange): Int {
        val row = padRow(bar)
        val page = getRGB(0, row)
        return (0 until width).first { x -> getRGB(x, row) != page }
    }

    // Where the bar's fill ends on its padding row, or null if it has none to measure.
    private fun BufferedImage.fillEnd(bar: IntRange): Int? {
        val row = padRow(bar)
        val probe = barStart(bar) + FillProbe
        val fill = getRGB(probe, row)
        return (probe until width).firstOrNull { x -> colorDistance(getRGB(x, row), fill) > Tolerance }
    }

    // Among [rows] and [columns], the color furthest from [from].
    private fun BufferedImage.furthest(columns: IntRange, rows: IntRange, from: Int): Int =
        rows.flatMap { y -> columns.map { x -> getRGB(x, y) } }.maxBy { colorDistance(it, from) }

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

// A bar's vertical padding, in px: 16 dp.
private const val BarPadding = 56

// How far into the bar its fill is sampled, past its rounded corner, in px.
private const val FillProbe = 60

// How wide, in px, the strips either side of the fill's end are that the text is looked at in, and
// how far from it they start, past its blending.
private const val Window = 40
private const val Edge = 8

// The least color distance that counts as ink, and the most that counts as the same color.
private const val Ink = 150
private const val Tolerance = 6

// January 24, 2024, noon, in UTC: none of the months shown is the current one, as in the screenshots.
private val Today = FixedTimeProvider(LocalDateTime.of(2024, 1, 24, 12, 0))

// The sample's month: the screenshots'.
private val November = SampleBudgetState

// This month with [spent] on the groceries, the first budget.
private fun BudgetScreenState.withGroceries(spent: Double) =
    copy(
        budgets = budgets.mapIndexed { i, budget -> if (i == 0) budget.copy(spentAmount = spent) else budget }
            .toImmutableList()
    )
