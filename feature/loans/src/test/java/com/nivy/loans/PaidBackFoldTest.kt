package com.nivy.loans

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
import com.nivy.loans.loan.LoansOneList
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.util.Locale

/**
 * The loans paid back unfold and fold in 200 ms: unfolded, their rows fade in under the panel's
 * header, in their places; folded, they fade out there, leaving the header alone. Measured on frames
 * 20 ms apart, the fold turned once the first frame is drawn.
 */
class PaidBackFoldTest {
    private val frames = mutableListOf<BufferedImage>()
    private var page = 0
    private var panel = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `unfolded, the loans paid back fade in under the header`() {
        // given
        val folded = atRest(unfolded = false)
        val unfolded = atRest(unfolded = true)

        // when
        animate(unfolded = true)

        // then
        moving(first = folded, rest = unfolded, unfolded = unfolded, rows = rows(folded, unfolded))
    }

    @Test
    fun `folded, they fade out, leaving the header alone`() {
        // given
        val unfolded = atRest(unfolded = true)
        val folded = atRest(unfolded = false)

        // when
        animate(unfolded = false)

        // then
        moving(first = unfolded, rest = folded, unfolded = unfolded, rows = rows(folded, unfolded))
    }

    // What a fold has in common, checked against [first], the list at rest as it shows, [rest], and
    // [unfolded], the list at rest with the rows, which lie on [rows]: the first frame is drawn as at
    // rest, nothing fading in as the list shows; 80 ms in, the rows are partly drawn; 300 ms in, the
    // list is drawn as at rest, but for the arrow at the header's end, which turns at its own pace.
    private fun moving(first: BufferedImage, rest: BufferedImage, unfolded: BufferedImage, rows: IntRange) {
        assertTrue("the list is drawn as at rest as it shows", frames.first().same(first))
        val change = frames.indexOfFirst { !it.same(frames.first()) }
        assertTrue("the list changes", change > 0)
        val shown = frames.after(change, 80).ink(rows) / unfolded.ink(rows)
        assertTrue("80 ms in, the rows are partly drawn: %.2f".format(shown), shown in Partly)
        assertTrue("300 ms in, the list is drawn as at rest", frames.after(change, 300).same(rest))
    }

    // Where the rows lie: from under the header, where the panel ends folded, to where it ends
    // unfolded.
    private fun rows(folded: BufferedImage, unfolded: BufferedImage): IntRange =
        folded.panelBottom() + 1..unfolded.panelBottom()

    // The list folded the other way, then as [unfolded] says once the first frame is drawn.
    private fun animate(unfolded: Boolean) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            var shown by remember { mutableStateOf(!unfolded) }
            LaunchedEffect(Unit) {
                withFrameNanos {}
                shown = unfolded
            }
            Loans(shown)
        }
    }

    // The list drawn as it rests, unfolded or folded, the frames taken so far dropped.
    private fun atRest(unfolded: Boolean): BufferedImage {
        paparazzi.snapshot { Loans(unfolded) }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    // The list without the screen's bottom bar, so that the panel of the loans paid back is the last
    // thing drawn: the car still open, and two loans paid back.
    @Composable
    private fun Loans(unfolded: Boolean) {
        NivyPreview(theme = Theme.LIGHT, timeProvider = LoanSamples.FixedTime) {
            page = MaterialTheme.colorScheme.background.toArgb()
            panel = MaterialTheme.colorScheme.surfaceVariant.toArgb()
            LoansOneList(
                state = LoanSamples.listState(open = listOf(LoanSamples.CarShown)),
                paidBackUnfolded = unfolded,
                setPaidBackUnfolded = {},
                onBack = {},
                onOpen = {},
                onReorder = {},
            )
        }
    }

    // The last row the panels' color is drawn on, down the middle.
    private fun BufferedImage.panelBottom(): Int = (height - 1 downTo 0).first { getRGB(width / 2, it) == panel }

    // The most ink among [rows]: the color furthest from the page's.
    private fun BufferedImage.ink(rows: IntRange): Double =
        rows.maxOf { y -> (0 until width).maxOf { x -> colorDistance(getRGB(x, y), page) } }.toDouble()

    // Whether this frame is [other], pixel for pixel, on its first half: the arrow lies on the second.
    private fun BufferedImage.same(other: BufferedImage): Boolean {
        val columns = width / 2
        return getRGB(0, 0, columns, height, null, 0, columns)
            .contentEquals(other.getRGB(0, 0, columns, height, null, 0, columns))
    }

    // The frame [millis] after the one at [index].
    private fun List<BufferedImage>.after(index: Int, millis: Int) =
        this[(index - 1 + millis / FrameMillis).coerceAtMost(lastIndex)]
}

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 600L

// How much of the ink counts as part of it.
private val Partly = 0.05..0.95
