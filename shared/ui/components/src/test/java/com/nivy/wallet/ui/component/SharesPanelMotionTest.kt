package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import com.nivy.design.system.colors.Nivy
import com.nivy.ui.R
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.firstChange
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.sameRow
import com.nivy.wallet.NivyPreview
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.util.UUID

/**
 * A part picked on a [SharesPanel]: its row glides from its place to the first, taking the accent's fill on
 * the way, as the other slices fade, all in 200 ms. Measured on frames 20 ms apart.
 */
class SharesPanelMotionTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `the row picked glides to the first place`() {
        // given
        paparazzi.snapshot { Panel(Picked) }
        val rest = frames.removeAt(frames.lastIndex).also { frames.clear() }

        // when
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            var picked by remember { mutableStateOf<PickedPart?>(null) }
            LaunchedEffect(Unit) {
                withFrameNanos {}
                picked = Picked
            }
            Panel(picked)
        }

        // then
        val change = frames.firstChange(0 until rest.height)
        assertTrue("something changes", change > 0)
        val end = checkNotNull(rest.filledRow())
        val tops = frames.mapNotNull { it.filledRow() }
        assertTrue("the row is seen on its way up: $tops, to $end", tops.distinct().size > 2)
        assertTrue("it only goes up: $tops, to $end", tops.zipWithNext().all { (a, b) -> b <= a })
        val (x, y) = frames.first().slice()
        val (before, midway, after) = listOf(frames.first(), frames[change - 1 + 60 / FrameMillis], rest)
            .map { it.getRGB(x, y) }
        assertTrue(
            "60 ms in, another slice is on its way to its faded color",
            colorDistance(midway, before) > Clear && colorDistance(midway, after) > Clear,
        )
        val done = frames[change - 1 + 300 / FrameMillis]
        assertTrue("300 ms in, it's drawn as at rest", (0 until rest.height).all { y -> done.sameRow(rest, y) })
    }

    @Composable
    private fun Panel(picked: PickedPart?) {
        NivyPreview(theme = Theme.LIGHT) {
            Box(Modifier.fillMaxSize().padding(top = 40.dp)) {
                SharesPanel(
                    title = "By category",
                    legend = "November",
                    parts = Parts.toImmutableList(),
                    total = Parts.sumOf { it.amount },
                    currency = "EUR",
                    most = R.string.shares_took_the_most,
                    picked = picked,
                    onPick = {},
                    onOpen = {},
                )
            }
        }
    }

    // The top of the row filled with the accent, or nearly, seen at its start, before its tick.
    private fun BufferedImage.filledRow(): Int? {
        fun filled(y: Int) = colorDistance(getRGB(px(RowStart), y), Nivy.toArgb()) < Clear
        return (0 until height).firstOrNull { y -> filled(y) && filled(y + px(MinRow)) }
    }

    // A place on a slice that isn't picked, the largest: in the middle of the longest run of its color.
    private fun BufferedImage.slice(): Pair<Int, Int> = (0 until height)
        .map { y -> (0 until width).filter { x -> getRGB(x, y) == Parts[0].color.toArgb() } to y }
        .maxBy { (xs, _) -> xs.size }
        .let { (xs, y) -> xs[xs.size / 2] to y }

    private fun px(dp: Double) = (dp * PxPerDp).toInt()
}

private val Parts = listOf(
    SharePart(UUID(0, 1), "Groceries", Color(0xFF14AA66), 500.0),
    SharePart(UUID(0, 2), "Eating out", Color(0xFFCC7722), 300.0),
    SharePart(UUID(0, 3), "Transport", Color(0xFFBB3366), 200.0),
    SharePart(UUID(0, 4), "Bills", Color(0xFF227799), 100.0),
)
private val Picked = PickedPart(Parts.last().id)

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 800L

// A channel's sum away from a color that still counts as it.
private const val Clear = 40

// In dp: where a row's fill is seen, before what's written on it, and how tall it is at least.
private const val RowStart = 40.0
private const val MinRow = 24.0
