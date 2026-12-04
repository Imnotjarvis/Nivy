package com.nivy.design.system.motion

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.Alignment

// How a block comes and goes where it lies, as a panel's fold: what's around it makes room for it,
// or closes up behind it, rather than jumping.

/**
 * A block opening in place, in 200 ms: it grows from nothing to its height as it
 * fades in, shown from its top down, and what's under it follows.
 */
fun openInPlace(): EnterTransition =
    expandVertically(appearTween(), expandFrom = Alignment.Top) + fadeIn(appearTween())

/**
 * A block closing in place, in 200 ms: it shrinks to nothing as it fades out, hidden
 * from its bottom up, and what's under it follows.
 */
fun closeInPlace(): ExitTransition =
    shrinkVertically(appearTween(), shrinkTowards = Alignment.Top) + fadeOut(appearTween())
