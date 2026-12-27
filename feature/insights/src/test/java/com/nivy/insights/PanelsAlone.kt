package com.nivy.insights

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import com.nivy.data.insights.SavedPanel

/**
 * The [panels] of an answer one under the other, out of a chat: as [AnswerPanel] draws each, a salary
 * split's slider on the share its question asked until it's moved.
 */
@Composable
internal fun AnswerPanels(panels: List<SavedPanel>, currency: String, lent: LentPanels) {
    val splitStop = rememberSplitStop()
    panels.forEach { panel -> AnswerPanel(panel, currency, lent, splitStop, around = { it() }) }
}

/** The stop of a split drawn by itself, out of a chat: its own for as long as it's drawn. */
@Composable
internal fun rememberSplitStop(): SplitStop =
    remember { SplitStop(mutableStateMapOf(), SplitPlace(turn = 0, scene = 0, panel = "")) }
