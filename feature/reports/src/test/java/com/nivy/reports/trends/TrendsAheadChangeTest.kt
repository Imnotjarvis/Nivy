package com.nivy.reports.trends

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.assertTurnsInPlace
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.awt.image.BufferedImage

/**
 * A month of the three ahead tapped, and tapped again to go back, one of the panel's views turns into
 * the other where it is, its title and what's the same in both staying. The panel is as tall in both
 * views: a marker under it never moves. On phones 360 and 411 dp wide, on frames 20 ms apart, the
 * month picked once the first frame is drawn.
 */
@RunWith(TestParameterInjector::class)
class TrendsAheadChangeTest(
    @TestParameter
    private val width: Width,
) {
    enum class Width(val px: Int) { Narrow(1260), Wide(1440) }

    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Before
    fun setWidth() {
        paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = width.px))
    }

    @Test
    fun `the nearest month picked takes the ridges' place, nothing under the panel moving`() {
        changes(from = null, to = 0)
    }

    @Test
    fun `the furthest month picked takes the ridges' place, nothing under the panel moving`() {
        changes(from = null, to = ForecastMonths - 1)
    }

    @Test
    fun `back to the ridges takes the month's place, nothing under the panel moving`() {
        changes(from = ForecastMonths - 1, to = null)
    }

    private fun changes(from: Int?, to: Int?) {
        // given
        val rest = atRest(to)

        // when
        animate(from, to)

        // then
        frames.assertTurnsInPlace(rest)
        // and the marker under the panel stays where it was in every frame
        val marker = frames.first().markerTop()
        frames.forEachIndexed { index, frame ->
            assertEquals("frame $index: the marker under the panel", marker, frame.markerTop())
        }
    }

    // [from], then [to], once the first frame is drawn.
    private fun animate(from: Int?, to: Int?) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            Screen {
                var picked by remember { mutableStateOf(from) }
                LaunchedEffect(Unit) {
                    withFrameNanos {}
                    picked = to
                }
                picked
            }
        }
    }

    // The panel with [picked] as it rests, the frames taken so far dropped.
    private fun atRest(picked: Int?): BufferedImage {
        paparazzi.snapshot { Screen { picked } }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    // The panel on the page, a marker under it.
    @Composable
    private fun Screen(picked: @Composable () -> Int?) {
        NivyPreview(theme = Theme.DARK, timeProvider = TrendsSample.November9) {
            Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                Spacer(Modifier.height(24.dp))
                AheadSample(picked())
                Spacer(
                    Modifier
                        .padding(16.dp)
                        .fillMaxWidth()
                        .height(24.dp)
                        .background(Marker)
                )
            }
        }
    }

    // The first row with the marker's color in it.
    private fun BufferedImage.markerTop(): Int {
        val marker = Marker.toArgb()
        return (0 until height).first { y -> getRGB(width / 2, y) == marker }
    }
}

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val Duration = 600L

// A color nothing else is drawn in.
private val Marker = Color(0xFFFF00FF)
