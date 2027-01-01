package com.nivy.ui.testing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.retain.LocalRetainedValuesStoreProvider
import androidx.compose.runtime.retain.retainManagedRetainedValuesStore
import androidx.compose.runtime.setValue

/**
 * The app's lock, for a test to put on over a page: the page leaves the screen, and is drawn anew once it's
 * unlocked, with what it retained, as in the app's activity. Android recreating the page does the same to it.
 */
class TestLock {
    private var on by mutableStateOf(false)

    /** Locks the app, then unlocks it. */
    val steps: Array<() -> Unit> = arrayOf({ on = true }, { on = false })

    /** Draws the [page] while the app isn't locked. */
    @Composable
    fun Under(page: @Composable () -> Unit) {
        val kept = retainManagedRetainedValuesStore()
        if (!on) LocalRetainedValuesStoreProvider(kept, page)
    }
}
