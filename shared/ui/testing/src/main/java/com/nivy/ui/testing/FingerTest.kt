package com.nivy.ui.testing

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import org.junit.Rule

/**
 * A test that puts a finger on a page and moves it, as the phone sends it, for what the phone clicks
 * or ticks meanwhile ([felt]).
 */
abstract class FingerTest {
    private lateinit var root: RootForTest

    /** What the phone played, in turn. */
    protected val felt = mutableListOf<HapticFeedbackType>()

    @get:Rule
    val paparazzi = measuringPaparazzi {}

    /**
     * Draws [page] and, once it's at rest, puts a finger down at the first point of [path], takes it
     * straight to each of the others, and lifts it at the last, still by then, so nothing is flung. One
     * point alone is a tap.
     */
    protected fun touch(page: @Composable () -> Unit, path: () -> List<Offset>) {
        var lifted = false
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x())
        paparazzi.gif(start = 0, end = TouchMillis, fps = Fps) {
            val view = LocalView.current
            root = view as RootForTest
            LaunchedEffect(view) {
                repeat(RestFrames) { withFrameNanos {} }
                view.follow(path())
                lifted = true
            }
            CompositionLocalProvider(LocalHapticFeedback provides Felt()) { page() }
        }
        check(lifted) { "The finger was still down on the last frame: its path takes more than $TouchMillis ms" }
    }

    /** Where on the page the last part tagged or described as [name] is, as a sheet comes after its page. */
    protected fun part(name: String): Rect = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
        .last {
            it.config.getOrNull(SemanticsProperties.TestTag) == name ||
                name in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        }
        .boundsInRoot

    /** The point this far [across] this part, from 0 to 1, and halfway down it, or as far [down]. */
    protected fun Rect.at(across: Float, down: Float = Half): Offset =
        Offset(left + width * across, top + height * down)

    // Each event on a frame of its own.
    private suspend fun View.follow(path: List<Offset>) {
        val down = SystemClock.uptimeMillis()
        suspend fun send(action: Int, at: Offset) {
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, at.x, at.y, 0)
            dispatchTouchEvent(event)
            event.recycle()
            withFrameNanos {}
        }
        send(MotionEvent.ACTION_DOWN, path.first())
        path.zipWithNext { from, to ->
            for (step in 1..LegFrames) send(MotionEvent.ACTION_MOVE, lerp(from, to, step.toFloat() / LegFrames))
        }
        if (path.size > 1) repeat(StillFrames) { send(MotionEvent.ACTION_MOVE, path.last()) }
        send(MotionEvent.ACTION_UP, path.last())
    }

    private inner class Felt : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            felt += hapticFeedbackType
        }
    }

    private companion object {
        const val Half = 0.5f
        const val Fps = 25

        // The time a sheet takes to open, and a list to settle.
        const val RestFrames = 10

        // From one point of the path to the next.
        const val LegFrames = 20
        const val StillFrames = 5
        const val TouchMillis = 3_000L
    }
}
