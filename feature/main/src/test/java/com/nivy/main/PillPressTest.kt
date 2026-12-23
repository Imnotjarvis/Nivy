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
import com.nivy.base.model.Theme
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.hypot
import kotlin.math.roundToInt

// Android times a press with a clock that never goes back, not even as the next test starts again
// from 0: the circle only grows on frames later than any test's before.
private const val AfterAllTests = 60_000L

class PillPressTest {
    private var rest: IntArray? = null
    private var furthest = 0.0

    @get:Rule
    val paparazzi = measuringPaparazzi(screenHeight = 1500) { image ->
        val left = (PhonePillMargin * PxPerDp).roundToInt()
        val top = image.height - (63 * PxPerDp).roundToInt()
        val width = (55 * PxPerDp).roundToInt()
        val height = (59 * PxPerDp).roundToInt()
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
        try {
            paparazzi.gif(start = AfterAllTests, end = AfterAllTests + 1200L, fps = 25) {
                NivyPreview(theme = Theme.LIGHT) {
                    val view = LocalView.current
                    LaunchedEffect(view) {
                        repeat(2) { withFrameNanos {} }
                        val down = SystemClock.uptimeMillis()
                        fun send(action: Int) {
                            val x = ((PhonePillMargin + 9) * PxPerDp).toFloat()
                            val y = view.height - (33.5 * PxPerDp).toFloat()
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
            assertTrue("Home's press radius was $furthest dp", furthest in 20.0..23.5)
        } finally {
            AppCornerRadius.setting = null
        }
    }
}
