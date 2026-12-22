package com.nivy.loans

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.nivy.base.model.LoanType
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Palette
import com.nivy.design.system.colors.headerTintOver
import com.nivy.design.system.colors.toComposeColor
import com.nivy.loans.loan.UI
import com.nivy.loans.loan.sampleLoanScreenState
import com.nivy.loans.loandetails.Header
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.pure.loan.LoanProgress
import com.nivy.wallet.ui.previewLoan
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * A record added, a loan's bar glides to what's paid now, on the loan's page and on the loans list;
 * the numbers change at once. Measured on frames 20 ms apart, the state changing once the first
 * frame is drawn.
 */
class LoanBarsMotionTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `a loan's bar glides to what's paid now`() {
        // given
        val paid = LoanProgress(total = 1_300.0, paid = 600.0, interestPaid = 50.0)
        val old = atRest { Page(Progress) }
        val rest = atRest { Page(paid) }

        // when
        animate { Page(changing(from = Progress, to = paid)) }

        // then
        gliding(old, rest, start = PageBarStart)
    }

    @Test
    fun `a loan's bar on the list glides to what's paid now`() {
        // given
        val sample = sampleLoanScreenState()
        val loan = sample.pendingLoans.single()
        val from = sample.copy(
            pendingLoans = listOf(loan.copy(amountPaid = 2_100.0, percentPaid = 0.3)).toImmutableList()
        )
        val old = atRest { NivyPreview(theme = Theme.LIGHT) { UI(state = from) } }
        val rest = atRest { NivyPreview(theme = Theme.LIGHT) { UI(state = sample) } }

        // when
        animate { NivyPreview(theme = Theme.LIGHT) { UI(state = changing(from = from, to = sample)) } }

        // then
        gliding(old, rest, start = ListBarStart)
    }

    // What a bar gliding has in common, from [old] to [rest]: 100 ms after the change its fill ends
    // between its old place and its new one, and 300 ms after it's drawn as at rest. The bar is
    // the rows drawn otherwise just above the last, under the numbers that change with it and over
    // the grey line that says how much is paid, and starts at [start].
    private fun gliding(old: BufferedImage, rest: BufferedImage, start: Int) {
        val bar = (0 until rest.height).filter { y -> !old.same(rest, y..y) }.runs().let { it[it.lastIndex - 1] }
        val row = (bar.first + bar.last) / 2
        val change = frames.indexOfFirst { !it.same(frames.first(), bar) }
        assertTrue("the bar changes", change > 0)
        val from = old.fillEnd(row, start)
        val to = rest.fillEnd(row, start)
        val at = frames.after(change, 100).fillEnd(row, start)
        val between = minOf(from, to) + 1 until maxOf(from, to)
        assertTrue("100 ms in, the fill ends between $from px and $to px: $at px", at in between)
        assertTrue("300 ms in, the bar is drawn as at rest", frames.after(change, 300).same(rest, 0 until rest.height))
    }

    // [from], then [to], once the first frame is drawn.
    @Composable
    private fun <T> changing(from: T, to: T): T {
        var state by remember { mutableStateOf(from) }
        LaunchedEffect(Unit) {
            withFrameNanos {}
            state = to
        }
        return state
    }

    private fun animate(content: @Composable () -> Unit) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) { content() }
    }

    // [content] drawn as it rests, the frames taken so far dropped.
    private fun atRest(content: @Composable () -> Unit): BufferedImage {
        paparazzi.snapshot { content() }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    // The loan's page header, with [progress].
    @Composable
    private fun Page(progress: LoanProgress) {
        NivyPreview(theme = Theme.LIGHT) {
            Header(
                loan = Car,
                baseCurrency = "EUR",
                progress = progress,
                itemColor = Car.color.value.toComposeColor().headerTintOver(MaterialTheme.colorScheme.surface),
                onEditLoan = {},
                onDeleteLoan = {},
                onAddRecord = {},
            )
        }
    }

    // Where the fill of the bar that crosses [row] from [start] ends: the first color that isn't the
    // fill's, sampled past its rounded corner.
    private fun BufferedImage.fillEnd(row: Int, start: Int): Int {
        val probe = start + FillProbe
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

// How far into a bar its fill is sampled, past its rounded corner, in px, and how far a color may
// be from it to count as the fill, blended at its edge.
private const val FillProbe = 20
private const val Blending = 6

// Where a loan's bar starts, in px: on its page 32 dp in, its panel's 16 dp and its own 16, and on
// the list 84 dp, its panel's 16 dp, its row's 16 and the 52 its icon takes before the name.
private const val PageBarStart = 112
private const val ListBarStart = 294

// A car borrowed, part paid back, as the loan's page screenshot shows it.
private val Car = previewLoan("Car", amount = 1_300.0, color = Palette.Blue, type = LoanType.BORROW)
private val Progress = LoanProgress(total = 1_300.0, paid = 200.0, interestPaid = 50.0)
