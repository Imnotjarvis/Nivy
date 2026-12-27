package com.nivy.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * How many times what the pages show has changed from outside them since the app opened, as Undo
 * and a download of exchange rates do, or another day by the time the app is back on screen. A page
 * that loads as it opens, in a LaunchedEffect, takes it as its key: it loads again after each, and
 * keeps what's typed or picked on it, and where it's scrolled to. It's static so that all of a page
 * is drawn again too, for what it says of today: the day before's "Today" loads the same.
 */
val LocalOutsideChanges = staticCompositionLocalOf { 0 }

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
