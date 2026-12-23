package com.nivy.wallet.ui.edit.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * An editor's reading of the item it opens on, in its view model's [scope]. The view model is the same one
 * each time the editor opens, still holding the item it showed last: what it holds is this opening's once
 * that's [loaded]. The page is there to tap from its first frame, so what's done on it waits for its item
 * ([whenRead]).
 */
@Stable
class EditorReading(private val scope: CoroutineScope) {
    // How many times an item was read and shown whole.
    private var shown by mutableIntStateOf(0)
    private var reading: Job? = null
    private var found = false

    /** Reads and shows an item with [item], false when there's none to show: the editor closes then. */
    fun read(item: suspend CoroutineScope.() -> Boolean) {
        reading = scope.launch {
            found = false
            found = item()
            if (found) shown++
        }
    }

    /** Whether this opening's item is read and shown whole. */
    @Composable
    fun loaded(): Boolean {
        val shownBefore = remember { shown }
        return shown != shownBefore
    }

    /** Does [change] to the item, once it's read; to none when there's none to show. */
    fun whenRead(change: () -> Unit) {
        val reading = reading
        if (reading?.isActive == true) {
            scope.launch {
                reading.join()
                if (found) change()
            }
        } else if (found) {
            change()
        }
    }
}
