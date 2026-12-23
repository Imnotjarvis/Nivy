package com.nivy.ui.testing

import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry

/**
 * Android's Back, for a test to press or to hold: the one Paparazzi hands a screen is a new one each
 * time it's asked for. Provide it as `LocalOnBackPressedDispatcherOwner`.
 */
class TestBack : OnBackPressedDispatcherOwner {
    private val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    private var held = false

    /** What reached Android, as nothing in the app took it: Back would leave the app. */
    var left = 0
        private set

    override val lifecycle: Lifecycle get() = registry
    override val onBackPressedDispatcher = OnBackPressedDispatcher { left++ }

    /** The finger in from the left edge, or from [edge], as far as [progress], from 0 to 1. */
    fun hold(progress: Float, edge: Int = BackEventCompat.EDGE_LEFT) {
        val event = BackEventCompat(touchX = 0f, touchY = 0f, progress = progress, swipeEdge = edge)
        if (!held) onBackPressedDispatcher.dispatchOnBackStarted(event)
        held = true
        onBackPressedDispatcher.dispatchOnBackProgressed(event)
    }

    /** The finger lifted, or the button pressed. */
    fun letGo() {
        held = false
        onBackPressedDispatcher.onBackPressed()
    }

    /** The finger carried back to the edge. */
    fun carryBack() {
        held = false
        onBackPressedDispatcher.dispatchOnBackCancelled()
    }
}
