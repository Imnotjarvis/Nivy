package com.nivy.design.system.shapes

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.unit.dp

/**
 * The one outline of whatever can be tapped and isn't filled: a button, a chip, a choice that isn't
 * chosen, a search bar. In the panels' color it's faint, as what it holds says what it is: its
 * words, its icon, the tick of the chosen one beside it. On a panel or a colored header it wouldn't
 * show, so a button there is filled with the page's color (`surface`) instead, with no outline.
 */
val SoftOutline: BorderStroke
    @Composable
    @ReadOnlyComposable
    get() = BorderStroke(2.dp, MaterialTheme.colorScheme.surfaceVariant)
