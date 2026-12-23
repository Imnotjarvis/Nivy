package com.nivy.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/**
 * How many times what the pages show has changed from outside them since the app opened, as Undo
 * does. A page that loads as it opens, in a LaunchedEffect, takes it as its key: it loads again
 * after each. Home and the accounts tab hear of the changes themselves.
 */
val LocalOutsideChanges = compositionLocalOf { 0 }

/**
 * Loads a page as it opens, and again after each of the [LocalOutsideChanges]. [load] is told
 * which: only as the page opens does it start anew, and what's picked or typed on it stays after
 * the others. A page that serves more than one [screen] opens again with each.
 */
@Composable
fun PageLoadEffect(screen: Any? = null, load: suspend (opening: Boolean) -> Unit) {
    val changes = LocalOutsideChanges.current
    val changesAtOpening = remember(screen) { changes }
    val currentLoad by rememberUpdatedState(load)
    LaunchedEffect(screen, changes) { currentLoad(changes == changesAtOpening) }
}
