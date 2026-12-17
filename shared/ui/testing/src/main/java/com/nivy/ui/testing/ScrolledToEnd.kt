package com.nivy.ui.testing

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * A sheet's scroll past its end, where it stops, for a picture of what's at its foot. The sheet's
 * foot is measured after what it holds, so its end moves down once the sheet is first measured (the
 * end known, no longer Int.MAX_VALUE): a scroll made then starts past the end that stays.
 */
@Composable
fun rememberScrolledToEnd(): ScrollState {
    val first = remember { ScrollState(Int.MAX_VALUE) }
    val measured = first.maxValue < Int.MAX_VALUE
    return remember(measured) { if (measured) ScrollState(Int.MAX_VALUE) else first }
}
