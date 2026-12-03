package com.nivy.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nivy.wallet.data.model.MainTab

/**
 * The main screen's pages, [tab]'s showing, each drawn by [page]. Changing tabs, the old page fades
 * out first, then the new one fades in, growing to its size from a little smaller: Material's fade
 * through, for pages that don't lie side by side or one above another. A third of a second, all
 * told.
 */
@Composable
internal fun BoxWithConstraintsScope.TabPages(
    tab: MainTab,
    page: @Composable BoxWithConstraintsScope.(MainTab) -> Unit,
) {
    AnimatedContent(
        targetState = tab,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = { fadeThrough() },
        label = "main_tab",
    ) { shown ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            page(shown)
        }
    }
}

private fun fadeThrough(): ContentTransform {
    val comingIn = tween<Float>(InMillis, delayMillis = OutMillis, easing = LinearOutSlowInEasing)
    return (fadeIn(comingIn) + scaleIn(comingIn, initialScale = GrowFrom))
        .togetherWith(fadeOut(tween(OutMillis, easing = FastOutLinearInEasing)))
}

// The old page is gone in the first 90 ms; the new one comes in over the next 210 ms, from 92% of
// its size.
private const val OutMillis = 90
private const val InMillis = 210
private const val GrowFrom = 0.92f
