package com.nivy.wallet.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.nivy.design.system.motion.SwapInPlace
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.measuringPaparazzi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * What a sheet's choice swaps for another, taller or shorter: what's under it follows its height in 200 ms,
 * rather than jump. Measured on frames 20 ms apart, by where a block under it starts.
 */
class SwapInPlaceTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `what's under it follows as it grows`() = swap(from = Short, to = Tall)

    @Test
    fun `what's under it follows as it shrinks`() = swap(from = Tall, to = Short)

    private fun swap(from: Int, to: Int) {
        // when
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            var tall by remember { mutableIntStateOf(from) }
            LaunchedEffect(Unit) {
                withFrameNanos {}
                tall = to
            }
            Column {
                SwapInPlace(tall) { Box(Modifier.fillMaxWidth().height(it.dp).background(Color.LightGray)) }
                Box(Modifier.fillMaxWidth().height(40.dp).background(Under))
            }
        }

        // then
        val tops = frames.map { frame -> (0 until frame.height).first { frame.getRGB(0, it) == Under.toArgb() } }
        val (start, end) = listOf(from, to).map { (it * PxPerDp).toInt() }
        val change = tops.indexOfFirst { it != start }
        assertTrue("it moves: $tops", change > 0)
        val midway = tops[change - 1 + 100 / FrameMillis]
        assertTrue("100 ms in, it's on its way: $tops", midway in minOf(start, end) + 1 until maxOf(start, end))
        val steps = tops.zipWithNext { a, b -> b - a }
        assertTrue("it goes one way: $tops", steps.all { it >= 0 } || steps.all { it <= 0 })
        assertEquals("300 ms in, it's there", end, tops[change - 1 + 300 / FrameMillis])
    }
}

private const val Short = 100
private const val Tall = 300
private val Under = Color.Blue

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 800L
