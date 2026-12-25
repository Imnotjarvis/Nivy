package com.nivy.wallet.ui.theme.components

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.awt.image.BufferedImage
import kotlin.math.abs

// Android times a press with a clock that never goes back, not even as the next test starts again
// from 0: a press only grows on frames later than any test's before, so each starts a minute on.
private const val Minute = 60_000L
private var minutes = 0

/**
 * A press on an option of a [SegmentedTrack] shows where the option's fill would be, whatever the app's
 * corners: not over the track's whole height. All of the option takes the tap, the 8 dp over and under
 * the fill too. Measured on a track of two options as wide as each other, the first one selected.
 */
@RunWith(TestParameterInjector::class)
class SegmentedTrackPressTest {
    private val frames = mutableListOf<BufferedImage>()
    private val picked = mutableListOf<Int>()

    @get:Rule
    val paparazzi = measuringPaparazzi(screenHeight = 1500) { frames += it }

    @After
    fun reset() {
        AppCornerRadius.setting = null
    }

    @Test
    fun `a press is as big as the fill and has its corners`(@TestParameter("4", "16", "32") corners: Int) {
        // given
        AppCornerRadius.setting = corners.dp

        // when: the second option is held, off its middle
        touchTrack { view ->
            view.send(MotionEvent.ACTION_DOWN, across = 0.6f, down = 0f)
        }

        // then
        val (rest, held) = frames.first() to frames.last()
        val fill = rest.rows(0 until rest.width / 2) { x, y -> colorDistance(rest.getRGB(x, y), Nivy.toArgb()) < Clear }
        val press = rest.rows(rest.width / 2 until rest.width) { x, y ->
            colorDistance(rest.getRGB(x, y), held.getRGB(x, y)) > Shown
        }
        assertEquals("it's on the fill's rows", fill.keys, press.keys)
        val apart = press.map { (y, xs) -> xs.count() - fill.getValue(y).count() }
        assertTrue("each row is as wide as the fill's: $apart px apart", apart.all { abs(it) <= Smooth })
    }

    @Test
    fun `over and under the fill, a tap picks the option`() {
        // when: 2 dp inside the track's top, then inside its bottom
        touchTrack { view ->
            listOf(-NearEdge, NearEdge).forEach { down ->
                view.send(MotionEvent.ACTION_DOWN, across = 0.75f, down = down)
                withFrameNanos {}
                view.send(MotionEvent.ACTION_UP, across = 0.75f, down = down)
                repeat(5) { withFrameNanos {} }
            }
        }

        // then
        assertEquals("both taps pick the second option", listOf(1, 1), picked)
    }

    // The track in the screen's middle, 16 dp from its sides, [finger] on it once it's drawn.
    private fun touchTrack(finger: suspend (View) -> Unit) {
        val start = ++minutes * Minute
        paparazzi.gif(start = start, end = start + 1_000L, fps = 25) {
            NivyPreview(theme = Theme.LIGHT) {
                val view = LocalView.current
                LaunchedEffect(view) {
                    repeat(2) { withFrameNanos {} }
                    finger(view)
                }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SegmentedTrack(
                        labels = listOf("Categories", "Accounts"),
                        selected = 0,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) { picked += it }
                }
            }
        }
    }

    // A touch this far [across] the screen, from 0 to 1, and this many dp [down] from its middle.
    private fun View.send(action: Int, across: Float, down: Float) {
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now, action, width * across, height / 2 + down * PxPerDp.toFloat(), 0)
        dispatchTouchEvent(event)
        event.recycle()
    }

    // On each row with pixels that are [on] in these columns, the first to the last of them.
    private fun BufferedImage.rows(columns: IntRange, on: (x: Int, y: Int) -> Boolean): Map<Int, IntRange> =
        (0 until height).mapNotNull { y ->
            val xs = columns.filter { on(it, y) }
            if (xs.isEmpty()) null else y to xs.first()..xs.last()
        }.toMap()
}

// How near the fill's color a pixel is in it, and how far from its color at rest one is in the press: both
// about half of what they are inside.
private const val Clear = 200
private const val Shown = 25

// How far apart the two shapes' smoothed edges can be on a row, in pixels.
private const val Smooth = 3

// Inside the 56 dp track's edge, from its middle, in dp.
private const val NearEdge = 26f
