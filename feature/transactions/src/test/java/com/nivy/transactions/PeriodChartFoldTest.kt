package com.nivy.transactions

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
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * On an account's page, the chart folded closes in 200 ms, and the history under it
 * slides up with it, as far under the panel at every frame as at rest, rather than jumping or
 * trailing. Measured on frames 20 ms apart, on a screen tall enough for the whole page, the chart
 * open as the page shows and folded once the first frame is drawn.
 */
class PeriodChartFoldTest {
    private val frames = mutableListOf<BufferedImage>()
    private var page = 0

    @get:Rule
    val paparazzi = measuringPaparazzi(screenHeight = ScreenHeight) { frames += it }

    @Test
    fun `folding the chart slides the history up`() {
        // given
        val open = atRest(PageSample.State.copy(periodChartExpanded = true))
        val rest = atRest(PageSample.State)

        // when
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            Page {
                var expanded by remember { mutableStateOf(true) }
                LaunchedEffect(Unit) {
                    withFrameNanos {}
                    expanded = false
                }
                PageSample.State.copy(periodChartExpanded = expanded)
            }
        }

        // then
        assertTrue("the page is drawn open as it shows, without opening", frames.first().same(open))
        val change = frames.indexOfFirst { !it.same(frames.first()) }
        assertTrue("the page changes", change > 0)
        // The history's last row is the last thing drawn on the page.
        val (from, to) = open.lastInk() to rest.lastInk()
        val now = frames.after(change, 80).lastInk()
        assertTrue(
            "80 ms in, the history's row lies between its places: $to < $now < $from",
            now in to + 1 until from,
        )
        val gap = rest.gap()
        val apart = frames.drop(change).map { it.gap() }
        assertTrue("the history keeps $gap px under the panel at every frame: $apart", apart.all { it == gap })
        assertTrue("300 ms in, the page is drawn as at rest", frames.after(change, 300).same(rest))
    }

    // [state] drawn as it rests, the frames taken so far dropped.
    private fun atRest(state: TransactionsState): BufferedImage {
        paparazzi.snapshot { Page { state } }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    @Composable
    private fun Page(state: @Composable () -> TransactionsState) {
        NivyPreview(theme = Theme.LIGHT, timeProvider = PageSample.Today24) {
            NivyMaterial3Preview {
                page = MaterialTheme.colorScheme.surface.toArgb()
                SamplePage(state())
            }
        }
    }

    // The last row anything is drawn on.
    private fun BufferedImage.lastInk(): Int =
        (height - 1 downTo 0).first { y -> (0 until width).any { x -> getRGB(x, y) != page } }

    // The rows of page between the panel and the history under it, down the middle.
    private fun BufferedImage.gap(): Int {
        val x = width / 2
        val history = (height - 1 downTo 0).first { y -> getRGB(x, y) != page }
        val top = (history downTo 0).first { y -> getRGB(x, y) == page }
        return top - (top downTo 0).first { y -> getRGB(x, y) != page }
    }

    // Whether this frame is [other], pixel for pixel, on its first half: the panel's arrow, which turns
    // at its own pace, lies on the second.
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

// Taller than the phone's screen, in px, so the page ends on it with its chart open.
private const val ScreenHeight = 4_000
