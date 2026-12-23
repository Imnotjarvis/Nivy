package com.nivy.ui

import androidx.compose.runtime.compositionLocalOf

/**
 * How many times what the pages show has changed from outside them since the app opened, as Undo
 * does. A page that loads as it opens, in a LaunchedEffect, takes it as its key: it loads again
 * after each. Home and the accounts tab hear of the changes themselves.
 */
val LocalOutsideChanges = compositionLocalOf { 0 }
