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
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import org.junit.Rule

/**
 * A test that puts a finger on a page and moves it, as the phone sends it, for what the page does and
 * what the phone clicks or ticks meanwhile ([felt]).
 */
abstract class FingerTest {
    private lateinit var root: RootForTest

    /** What the phone played, in turn. */
    protected val felt = mutableListOf<HapticFeedbackType>()

    /** The phone the page is drawn on. */
    protected open val phone = phoneAt2x()

    @get:Rule
    val paparazzi = measuringPaparazzi {}

    /** Draws [page] and, once it's at rest, takes a finger along [path], as [Finger.touch] does. */
    protected fun touch(page: @Composable () -> Unit, path: () -> List<Offset>) = touches(page) { touch(path()) }

    /** Draws [page] and, once it's at rest, does what [finger] says, which can touch it more than once. */
    protected fun touches(page: @Composable () -> Unit, finger: suspend Finger.() -> Unit) {
        var done = false
        paparazzi.unsafeUpdateConfig(deviceConfig = phone)
        paparazzi.gif(start = 0, end = TouchMillis, fps = Fps) {
            val view = LocalView.current
            root = view as RootForTest
            LaunchedEffect(view) {
                Finger(view).run {
                    rest()
                    finger()
                }
                done = true
            }
            CompositionLocalProvider(LocalHapticFeedback provides Felt()) { page() }
        }
        check(done) { "The finger wasn't done on the last frame: its touches take more than $TouchMillis ms" }
    }

    /** Where on the page the last part tagged, described or written as [name] is, as a sheet comes after its page. */
    protected fun part(name: String): Rect = node(name).boundsInRoot

    /** Whether TalkBack says that the part [name] is in, as [part] finds it, is selected. */
    protected fun isSelected(name: String): Boolean = generateSequence(node(name)) { it.parent }
        .any { it.config.getOrNull(SemanticsProperties.Selected) == true }

    private fun node(name: String): SemanticsNode = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
        .last {
            it.config.getOrNull(SemanticsProperties.TestTag) == name ||
                name in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() ||
                it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { text -> text.text == name }
        }

    /** The point this far [across] this part, from 0 to 1, and halfway down it, or as far [down]. */
    protected fun Rect.at(across: Float, down: Float = Half): Offset =
        Offset(left + width * across, top + height * down)

    /** The finger, on the page drawn in [view]. */
    protected class Finger(private val view: View) {
        /**
         * Goes down at the first point of [path], straight to each of the others in [legFrames], the
         * fewer the faster, and up at the last, still by then, so nothing is flung. One point alone is a
         * tap. Each event is on a frame of its own. [end] can be that the phone takes the touch away.
         */
        suspend fun touch(path: List<Offset>, legFrames: Int = LegFrames, end: Int = MotionEvent.ACTION_UP) {
            val down = SystemClock.uptimeMillis()
            suspend fun send(action: Int, at: Offset) {
                val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, at.x, at.y, 0)
                view.dispatchTouchEvent(event)
                event.recycle()
                withFrameNanos {}
            }
            send(MotionEvent.ACTION_DOWN, path.first())
            path.zipWithNext { from, to ->
                for (step in 1..legFrames) send(MotionEvent.ACTION_MOVE, lerp(from, to, step.toFloat() / legFrames))
            }
            if (path.size > 1) repeat(StillFrames) { send(MotionEvent.ACTION_MOVE, path.last()) }
            send(end, path.last())
        }

        /** Leaves the page time to come to rest. */
        suspend fun rest() = repeat(RestFrames) { withFrameNanos {} }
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
