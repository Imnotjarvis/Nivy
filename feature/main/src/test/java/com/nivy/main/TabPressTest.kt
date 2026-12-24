package com.nivy.main

import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.Theme
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.hypot
import kotlin.math.roundToInt

// Android times a press with a clock that never goes back, not even as the next test starts again
// from 0: the circle only grows on frames later than any test's before, so each starts a minute on.
private const val Minute = 60_000L
private var minutes = 0

/**
 * A press on a tab shows a circle around its icon, 22 dp in radius, in either style of the bar, however
 * near the tab's edge the finger is: the pill's corners don't cut it, and the classic bar's tab, wider
 * than it, isn't filled. Measured as how far from the icon's middle the tab changes while it's held.
 */
@RunWith(TestParameterInjector::class)
class TabPressTest(
    @TestParameter
    private val style: BottomBarStyle,
) {
    private var rest: IntArray? = null
    private var furthest = 0.0

    @get:Rule
    val paparazzi = measuringPaparazzi(screenHeight = 1500) { image ->
        val tab = home()
        val left = (tab.left * PxPerDp).roundToInt()
        val top = image.height - (tab.top * PxPerDp).roundToInt()
        val width = (tab.width * PxPerDp).roundToInt()
        val height = (tab.height * PxPerDp).roundToInt()
        val pixels = image.getRGB(left, top, width, height, null, 0, width)
        val before = rest
        if (before == null) {
            rest = pixels
        } else {
            pixels.indices.forEach { index ->
                if (colorDistance(before[index], pixels[index]) > 15) {
                    val x = index % width - width / 2.0
                    val y = index / width - height / 2.0
                    furthest = maxOf(furthest, hypot(x, y) / PxPerDp)
                }
            }
        }
    }

    @Test
    fun `pressing Home near its edge shows a circle centered on the icon`() {
        AppCornerRadius.setting = 32.dp
        AppBottomBar.style = style
        val start = ++minutes * Minute
        try {
            paparazzi.gif(start = start, end = start + 1200L, fps = 25) {
                NivyPreview(theme = Theme.LIGHT) {
                    val view = LocalView.current
                    LaunchedEffect(view) {
                        repeat(2) { withFrameNanos {} }
                        val down = SystemClock.uptimeMillis()
                        fun send(action: Int) {
                            val tab = home()
                            val x = ((tab.left + 9) * PxPerDp).toFloat()
                            val y = view.height - ((tab.top - tab.height / 2) * PxPerDp).toFloat()
                            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)
                            view.dispatchTouchEvent(event)
                            event.recycle()
                        }
                        send(MotionEvent.ACTION_DOWN)
                        repeat(15) { withFrameNanos {} }
                        send(MotionEvent.ACTION_UP)
                    }
                    BoxWithConstraints(Modifier.fillMaxSize()) { SampleBottomBar() }
                }
            }
            assertTrue("$style: Home's press radius was $furthest dp", furthest in 20.0..23.5)
        } finally {
            AppCornerRadius.setting = null
            AppBottomBar.style = BottomBarStyle.PILL
        }
    }

    // Home's tab, in dp, its icon in its middle: how far in it starts, and how far up its top is from
    // the screen's bottom.
    private class Tab(val left: Double, val top: Double, val width: Double, val height: Double)

    // On the classic bar, what's of it inside the screen on both sides of its icon, 40 dp in.
    private fun home() = when (style) {
        BottomBarStyle.PILL -> Tab(left = PhonePillMargin, top = 63.0, width = 55.0, height = 59.0)
        BottomBarStyle.CLASSIC -> Tab(left = 0.0, top = 64.0, width = 80.0, height = 64.0)
    }
}
