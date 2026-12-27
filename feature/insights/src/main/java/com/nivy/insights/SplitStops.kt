package com.nivy.insights

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateMap

/** Which of a chat's salary splits: the [panel] of that id, in the [scene]-th scene of the turn asked at [turn]. */
@Immutable
data class SplitPlace(val turn: Long, val scene: Int, val panel: String)

/**
 * The stops the sliders of a chat's salary splits were left on; one that's not here is on the share its question
 * asked. They're the open page's ([InsightsViewModel.splitStops]), kept while another covers it, and never go
 * into the chat the phone keeps.
 */
internal typealias SplitStops = SnapshotStateMap<SplitPlace, Int>

/** Where the slider of the split at this [place] is, among the [stops] of its chat. */
@Stable
internal data class SplitStop(private val stops: SplitStops, private val place: SplitPlace) {
    /** The stop it was left on; null until it's moved. */
    val left: Int? get() = stops[place]

    fun moveTo(stop: Int) {
        stops[place] = stop
    }
}

/** That of a split drawn by itself, out of a chat: its own for as long as it's drawn. */
@Composable
internal fun rememberSplitStop(): SplitStop =
    remember { SplitStop(mutableStateMapOf(), SplitPlace(turn = 0, scene = 0, panel = "")) }
