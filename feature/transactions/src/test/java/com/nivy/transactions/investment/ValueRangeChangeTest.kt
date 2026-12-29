package com.nivy.transactions.investment

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import com.nivy.transactions.investment.GraphSample.Gaining
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.assertTurnsInPlace
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * Another range picked under an investment's graph, the graph with its dates, and what it comes to under the ranges,
 * turn into the new range's where they are, the dot at the line's start whole on the way. The ranges' own fill glides.
 * Measured on frames 20 ms apart, the range changing once the first frame is drawn.
 */
class ValueRangeChangeTest {
    private val frames = mutableListOf<BufferedImage>()
    private lateinit var root: RootForTest
    private lateinit var ranges: Rect

    @get:Rule
    val paparazzi = measuringPaparazzi {
        frames += it
        ranges = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
            .single { node -> node.config.getOrNull(SemanticsProperties.TestTag) == "value_range" }.boundsInRoot
    }

    @Test
    fun `another range takes the place of the one shown`() {
        turnsInPlace(from = ValueRange.All, to = ValueRange.ThreeMonths)
        // Blank, then with dates of its own.
        turnsInPlace(from = GraphSample.TooEarly, to = GraphSample.TwoWeeks)
    }

    private fun turnsInPlace(from: ValueRange, to: ValueRange) {
        // given
        paparazzi.snapshot { Panel { to } }
        val rest = frames.last()
        frames.clear()

        // when
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            Panel {
                var range by remember { mutableStateOf(from) }
                LaunchedEffect(Unit) {
                    withFrameNanos {}
                    range = to
                }
                range
            }
        }

        // then: over the ranges but for the panel's title and keys, which change at once, and under them
        val graph = (ranges.top - GraphHeight).toInt() until ranges.top.toInt()
        val under = ranges.bottom.toInt() + 1..ranges.bottom.toInt() + NotesHeight
        frames.assertTurnsInPlace(rest, rows = graph + under)
        frames.clear()
    }

    @Composable
    private fun Panel(range: @Composable () -> ValueRange) {
        root = LocalView.current as RootForTest
        NivyPreview(timeProvider = Now) { SampleGraph(Gaining, range()) }
    }

    private companion object {
        const val Fps = 50
        const val Duration = 500L

        // The plot, its dates and the room under them, 206 dp or more.
        const val GraphHeight = 200 * PxPerDp

        // What's said under the ranges, three lines at most, in pixels.
        const val NotesHeight = 350
    }
}
