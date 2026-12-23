package com.nivy.navigation

import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nivy.design.system.motion.appearTween
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Android's back gesture before it's let go. What it would close, a screen or a dialog, draws back
 * from its place as far as [progress], showing what's behind it, to say where letting go leads. Let go,
 * it closes from there; carried back to the screen's edge, it settles into its place.
 */
@Stable
class BackPreview internal constructor(private val scope: CoroutineScope, private val onBack: () -> Unit) {
    private var settling: Job? = null

    /** How far back it is, from 0 in its place to 1. */
    var progress by mutableFloatStateOf(0f)
        private set

    /** Which way it goes, with the finger: 1 right, -1 left, and 0 straight back for the Back button. */
    var side by mutableIntStateOf(0)
        private set

    /** Whether it's out of its place, or a gesture that may take it out has started. */
    var held by mutableStateOf(false)
        private set

    internal val callback = object : OnBackPressedCallback(enabled = false) {
        override fun handleOnBackStarted(backEvent: BackEventCompat) {
            settling?.cancel()
            side = when (backEvent.swipeEdge) {
                BackEventCompat.EDGE_LEFT -> 1
                BackEventCompat.EDGE_RIGHT -> -1
                else -> 0
            }
            held = true
            handleOnBackProgressed(backEvent)
        }

        override fun handleOnBackProgressed(backEvent: BackEventCompat) {
            progress = BackEasing.transform(backEvent.progress.coerceIn(0f, 1f))
        }

        override fun handleOnBackCancelled() = settle()

        // At once, for the swipe down (SwipeBack), which asks right after whether it left.
        override fun handleOnBackPressed() {
            // Held as its page or dialog went for another reason: there's nothing left to close.
            if (!isEnabled) return
            onBack()
            if (held) settleIfStillOpen()
        }
    }

    /** Settles into its place, from wherever the gesture left it. */
    internal fun settle() {
        if (!held) return
        settling?.cancel()
        settling = scope.launch {
            animate(progress, 0f, animationSpec = appearTween()) { value, _ -> progress = value }
            held = false
        }
    }

    // A dialog may take Back and stay open, one that only waits say. What closes says so as it composes
    // again, a frame or a few later, once its view model has it closed.
    private fun settleIfStillOpen() {
        settling?.cancel()
        settling = scope.launch {
            val letGo = withFrameNanos { it }
            while (withFrameNanos { it } - letGo < NanosToClose) continue
            if (callback.isEnabled) settle()
        }
    }
}

/**
 * Takes Back while [enabled], as a BackHandler does, and follows its gesture: draw what it closes as
 * far back as [BackPreview.progress] says. Of those enabled the last composed takes it.
 */
@Composable
fun rememberBackPreview(enabled: Boolean, onBack: () -> Unit): BackPreview {
    val scope = rememberCoroutineScope()
    val currentOnBack by rememberUpdatedState(onBack)
    val preview = remember(scope) { BackPreview(scope) { currentOnBack() } }
    SideEffect { if (enabled) preview.callback.isEnabled = true }

    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val lifecycle = LocalLifecycleOwner.current
    DisposableEffect(preview, dispatcher, lifecycle) {
        dispatcher?.addCallback(lifecycle, preview.callback)
        onDispose { preview.callback.remove() }
    }
    LaunchedEffect(preview, enabled) {
        if (enabled) {
            // Opened again while it closed, it's whole again.
            preview.settle()
        } else {
            // Off only once what it uncovers takes Back itself, as the frame ends: a second Back in
            // between would leave the app.
            preview.callback.isEnabled = false
        }
    }
    return preview
}

// Android's own for a back gesture: most of the way comes early, and past it the finger moves it little.
private val BackEasing = CubicBezierEasing(0.1f, 0.1f, 0f, 1f)

private const val NanosToClose = 100_000_000L
