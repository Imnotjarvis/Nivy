package com.nivy.transaction

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.domain.data.CustomExchangeRateState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * The editor's rows that come and go with what the transaction is open and close in 200 ms: a row grows
 * from nothing as it fades in, or shrinks as it fades out, the rows under it following, and so does the
 * note of the card it's paid with. Measured on the panel, on frames 20 ms apart, the editor changed once
 * the first frame is drawn.
 */
class EditTransactionBlocksTest {
    private lateinit var root: RootForTest
    private val frames = mutableListOf<BufferedImage>()

    // Where the category's name is on each of the frames, from the page's top, and once the editor's at rest.
    private val categoryTops = mutableListOf<Float>()
    private var restingTop = 0f

    @get:Rule
    val paparazzi = measuringPaparazzi {
        frames += it
        categoryTops += topOf("Category")
    }

    @Test
    fun `a transfer's rate opens on a row of its own, the rows under it sliding down`() {
        // given: no rate is known between the two currencies, so what the other account receives isn't shown
        val oneCurrency = HolidayMoney.copy(customExchangeRateState = CustomExchangeRateState())
        val between = HolidayMoney.copy(
            customExchangeRateState = CustomExchangeRateState(showCard = true, toCurrencyCode = "USD"),
        )
        val from = atRest(oneCurrency)
        val rest = atRest(between)

        // when
        animate(from = oneCurrency, to = between)

        // then
        moving(from = from, rest = rest, with = rest)
    }

    @Test
    fun `the due date's row closes, keeping its date while it goes`() {
        // given
        val planned = SampleExpense.copy(dueDate = SampleDue, repeatable = false)
        val plain = SampleExpense.copy(repeatable = false)
        val from = atRest(planned)
        val rest = atRest(plain)

        // when
        animate(from = planned, to = plain)

        // then
        moving(from = from, rest = rest, with = from)
    }

    @Test
    fun `a card's note opens in its row, and closes, the rows under it sliding`() {
        listOf(SampleExpense to PaidByCard, PaidByCard to SampleExpense).forEach { (from, to) ->
            // given
            atRest(from)
            val old = restingTop
            atRest(to)
            val new = restingTop

            // when
            animate(from, to)

            // then
            assertTrue("the category is where it rests as the editor shows", categoryTops.first() == old)
            val change = categoryTops.indexOfFirst { it != old }
            assertTrue("the category moves", change > 0)
            val now = categoryTops.after(change, 40)
            assertTrue(
                "40 ms in, the category lies between its places: $old, $now, $new",
                now > minOf(old, new) && now < maxOf(old, new),
            )
            assertTrue("300 ms in, the category is at rest", categoryTops.after(change, 300) == new)
        }
    }

    @Test
    fun `a row there from the start is drawn at once, and so is a card's note`() {
        // given
        val planned = PlannedRent.copy(creditCard = SampleVisa)
        val rest = atRest(planned)

        // when
        animate(from = planned, to = planned)

        // then
        assertTrue("the first frame is drawn as at rest", frames.first().same(rest))
    }

    @Test
    fun `as the transaction is read, a row that comes is drawn at once, and so is a card's note`() {
        // given: over what's left of the last transaction
        val rent = PlannedRent.copy(creditCard = SampleVisa)
        val rest = atRest(rent)

        // when
        animate(from = SampleExpense.copy(loaded = false), to = rent)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first()) }
        assertTrue("the editor changes", change > 0)
        assertTrue(
            "from the frame the row comes in, the editor is drawn as at rest",
            frames.drop(change).all { it.same(rest) },
        )
    }

    // What a row coming or going does, checked against [from] and [rest], the editor at rest before and
    // after, and [with], the one of them the row is drawn in: the first frame is drawn as at rest; 80 ms
    // in, what's under the row lies between its places, and what shows of the row above it is the row
    // partly faded; 300 ms in, the frame is drawn as at rest.
    private fun moving(from: BufferedImage, rest: BufferedImage, with: BufferedImage) {
        assertTrue("the editor is drawn as at rest as it shows", frames.first().same(from))
        val change = frames.indexOfFirst { !it.same(frames.first()) }
        assertTrue("the editor changes", change > 0)
        val at = frames.after(change, 80)
        val top = (0 until from.height).first { !from.row(it).contentEquals(rest.row(it)) }
        val panel = from.row(top).first()
        // What's under the row, drawn at rest where the row isn't, from where the frame 80 ms in draws
        // otherwise.
        val without = if (with === rest) from else rest
        val changed = (0 until at.height).firstOrNull { !at.row(it).contentEquals(without.row(it)) } ?: top
        val under = without.band(without.drawnFrom(changed, panel))
        val (old, new) = from.find(under, changed) to rest.find(under, changed)
        val now = at.find(under, changed)
        assertTrue(
            "80 ms in, what's under the row lies between its places: $old, $now, $new",
            now in minOf(old, new) + 1 until maxOf(old, new),
        )
        val shown = at.faded(with, changed until now, panel)
        assertTrue("80 ms in, the row is drawn partly: %.2f".format(shown), shown in Partly)
        assertTrue("300 ms in, the frame is drawn as at rest", frames.after(change, 300).same(rest))
    }

    // The editor drawn with [from], then [to] once the first frame is drawn.
    private fun animate(from: EditTransactionViewState, to: EditTransactionViewState) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            var state by remember { mutableStateOf(from) }
            LaunchedEffect(Unit) {
                withFrameNanos {}
                state = to
            }
            root = LocalView.current as RootForTest
            OnPhone { Editor(state) }
        }
    }

    // The editor drawn as it rests with [state], the frames taken so far dropped.
    private fun atRest(state: EditTransactionViewState): BufferedImage {
        paparazzi.snapshot {
            root = LocalView.current as RootForTest
            OnPhone { Editor(state) }
        }
        restingTop = categoryTops.last()
        categoryTops.clear()
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    private fun topOf(text: String): Float = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
        .first { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } }
        .boundsInRoot.top

    // The first row from [top] on that draws something on [background].
    private fun BufferedImage.drawnFrom(top: Int, background: Int): Int =
        (top until height).first { y -> row(y).any { it != background } }

    // The rows from [top] on, Band of them.
    private fun BufferedImage.band(top: Int): List<IntArray> = (top until top + Band).map { row(it) }

    // The first row from [top] on where [band] is drawn, or -1: text moved to another row can be drawn
    // a few pixels off.
    private fun BufferedImage.find(band: List<IntArray>, top: Int): Int =
        (top..height - band.size).firstOrNull { y -> misses(band, y) <= Misses } ?: -1

    // How many pixels of [band] this frame draws otherwise from row [y] on, counted up to past Misses.
    private fun BufferedImage.misses(band: List<IntArray>, y: Int): Int {
        var misses = 0
        for (i in band.indices) {
            val drawn = row(y + i)
            misses += drawn.indices.count { drawn[it] != band[i][it] }
            if (misses > Misses) break
        }
        return misses
    }

    // How much of what [whole] draws on [rows] this frame does, over [background]: every pixel lies
    // between the two, and of the ones drawn at all, the middle share; NaN when a pixel is something else.
    private fun BufferedImage.faded(whole: BufferedImage, rows: IntRange, background: Int): Double {
        val shares = mutableListOf<Double>()
        for (y in rows) {
            val drawn = row(y)
            val full = whole.row(y)
            for (x in drawn.indices) {
                val strength = colorDistance(full[x], background)
                val between = colorDistance(drawn[x], background) + colorDistance(drawn[x], full[x])
                if (between > strength + Rounding) return Double.NaN
                val share = colorDistance(drawn[x], background).toDouble() / strength
                if (strength > Strong && share > Faint) shares += share
            }
        }
        return shares.sorted().getOrElse(shares.size / 2) { Double.NaN }
    }

    // Row [y], as far as the panel goes.
    private fun BufferedImage.row(y: Int): IntArray =
        (width - 2 * PanelSide).let { getRGB(PanelSide, y, it, 1, null, 0, it) }

    // Whether this frame is [other], pixel for pixel.
    private fun BufferedImage.same(other: BufferedImage): Boolean =
        (0 until height).all { row(it).contentEquals(other.row(it)) }

    // What the frame [millis] after the one at [index] has.
    private fun <T> List<T>.after(index: Int, millis: Int): T =
        this[(index - 1 + millis / FrameMillis).coerceAtMost(lastIndex)]
}

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 600L

// The panel is 16 dp from the screen's sides.
private const val PanelSide = 56

// How many rows of pixels of what's under a row are looked for: enough to take in its text.
private const val Band = 100

// How many of its pixels a band found elsewhere may be drawn otherwise.
private const val Misses = 200

// How far, in the sum of its channels, a color blended over another may lie off the line between them.
private const val Rounding = 6

// How far from the panel, in the sum of its channels, a pixel of the row lies to be weighed, and how
// much of it must show to count as drawn.
private const val Strong = 60
private const val Faint = 0.02

// How much of the row counts as partly drawn.
private val Partly = 0.05..0.95
