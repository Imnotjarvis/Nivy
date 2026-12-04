package com.nivy.wallet.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.nivy.base.model.Theme
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * A panel's fold opens and closes in 200 ms: its legend and its chart grow from
 * nothing as they fade in, or shrink as they fade out, the panel's height following, and what's
 * under the panel with it. Measured on frames 20 ms apart, down the screen's middle, the panel
 * folded or opened once the first frame is drawn.
 */
class ChartPanelFoldTest {
    private val frames = mutableListOf<BufferedImage>()
    private var panel = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `a panel folded shrinks to its title, what's under it following`() {
        // given
        val open = atRest(expanded = true)
        val rest = atRest(expanded = false)

        // when
        animate(expanded = false)

        // then
        moving(first = open, open = open, rest = rest)
    }

    @Test
    fun `a panel opened grows the same way`() {
        // given
        val folded = atRest(expanded = false)
        val rest = atRest(expanded = true)

        // when
        animate(expanded = true)

        // then
        moving(first = folded, open = rest, rest = rest)
    }

    // What a fold has in common, checked against [first], the panel at rest as it shows, [rest], and
    // [open], the panel open at rest: the first frame is drawn as at rest, without opening; 80 ms
    // in, the panel's bottom edge and the mark under it lie between their places, and the chart, where
    // it's shown, is partly drawn; 300 ms in, the frame is drawn as at rest, but for the arrow at the
    // title's end, which turns at its own pace.
    private fun moving(first: BufferedImage, open: BufferedImage, rest: BufferedImage) {
        val from = frames.first()
        assertTrue("the panel is drawn as at rest as it shows", from.same(first))
        val change = frames.indexOfFirst { !it.same(frames.first()) }
        assertTrue("the panel changes", change > 0)
        val at = frames.after(change, 80)
        val (bottomFrom, bottomTo) = listOf(from.panelBottom(), rest.panelBottom()).sorted()
        val bottom = at.panelBottom()
        assertTrue(
            "80 ms in, the panel's bottom lies between its places: $bottomFrom < $bottom < $bottomTo",
            bottom in bottomFrom + 1 until bottomTo,
        )
        val (markFrom, markTo) = listOf(from.top(Mark.toArgb()), rest.top(Mark.toArgb())).sorted()
        val mark = at.top(Mark.toArgb())
        assertTrue(
            "80 ms in, the mark lies between its places: $markFrom < $mark < $markTo",
            mark in markFrom + 1 until markTo,
        )
        val shown = at.drawn(open.top(Chart.toArgb()) + Inside, Chart.toArgb())
        assertTrue("80 ms in, the chart is partly drawn: %.2f".format(shown), shown in Partly)
        assertTrue("300 ms in, the frame is drawn as at rest", frames.after(change, 300).same(rest))
    }

    // The panel open or folded as [expanded] says, the other way once the first frame is drawn.
    private fun animate(expanded: Boolean) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            var shown by remember { mutableStateOf(!expanded) }
            LaunchedEffect(Unit) {
                withFrameNanos {}
                shown = expanded
            }
            Screen(shown)
        }
    }

    // The panel drawn as it rests, open or folded, the frames taken so far dropped.
    private fun atRest(expanded: Boolean): BufferedImage {
        paparazzi.snapshot { Screen(expanded) }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    // A panel that folds, a block of one color for its chart, and a mark under it.
    @Composable
    private fun Screen(expanded: Boolean) {
        NivyPreview(theme = Theme.LIGHT) {
            panel = MaterialTheme.colorScheme.surfaceVariant.toArgb()
            Column(Modifier.fillMaxSize().background(Page)) {
                ChartPanel(
                    title = "Spending",
                    legend = { LegendDot(color = Chart, label = "November") },
                    expanded = expanded,
                    onExpandedChange = {},
                ) {
                    Box(Modifier.fillMaxWidth().height(ChartHeight).background(Chart))
                }
                Box(Modifier.fillMaxWidth().height(MarkHeight).background(Mark))
            }
        }
    }

    // The last row the panel's own color is drawn on, down the middle.
    private fun BufferedImage.panelBottom(): Int = (height - 1 downTo 0).first { getRGB(width / 2, it) == panel }

    // The first row [color] is drawn on, down the middle, or -1.
    private fun BufferedImage.top(color: Int): Int =
        (0 until height).firstOrNull { getRGB(width / 2, it) == color } ?: -1

    // How much of [color] is drawn over the panel on row [y] of the middle; NaN when another color is.
    private fun BufferedImage.drawn(y: Int, color: Int): Double {
        val pixel = getRGB(width / 2, y)
        val whole = colorDistance(color, panel)
        val between = colorDistance(pixel, panel) + colorDistance(pixel, color) <= whole + Rounding
        return if (between) colorDistance(pixel, panel).toDouble() / whole else Double.NaN
    }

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

// The page, the chart and the mark under the panel: colors drawn nowhere else.
private val Page = Color.White
private val Chart = Color(0xFF2E6BD1)
private val Mark = Color(0xFFD1612E)

// Tall enough a chart that, 80 ms into a fold, some of it shows under the legend.
private val ChartHeight = 240.dp
private val MarkHeight = 40.dp

// How far, in px, into the chart its color is read.
private const val Inside = 4

// How far, in the sum of its channels, a color blended over another may lie off the line between them.
private const val Rounding = 3

// How much of the color counts as part of it.
private val Partly = 0.05..0.95
