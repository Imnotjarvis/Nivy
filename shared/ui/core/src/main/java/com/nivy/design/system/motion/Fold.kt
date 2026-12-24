package com.nivy.design.system.motion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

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

/**
 * A block that holds one thing or another, as a sheet's fields for what's picked over them: [target]'s fades
 * in where the one before it was as that fades out, and the block goes from the height of one to the other's
 * in the same 200 ms, so what's under it, and the sheet it's in, follow. Targets with the same [contentKey]
 * are the same thing, whose changes show at once.
 */
@Composable
fun <T> SwapInPlace(
    target: T,
    modifier: Modifier = Modifier,
    contentKey: (T) -> Any? = { it },
    content: @Composable ColumnScope.(T) -> Unit,
) {
    AnimatedContent(
        targetState = target,
        modifier = modifier,
        transitionSpec = {
            fadeIn(appearTween()) togetherWith fadeOut(appearTween()) using SizeTransform { _, _ -> appearTween() }
        },
        contentAlignment = Alignment.TopStart,
        label = "swap",
        contentKey = contentKey,
    ) { shown ->
        Column { content(shown) }
    }
}
