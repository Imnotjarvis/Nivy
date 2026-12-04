package com.nivy.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.nivy.wallet.data.model.MainTab
import kotlin.math.abs

/**
 * The main screen's pages, [tab]'s showing, each drawn by [page]. Changing tabs, the old page fades
 * out first, then the new one fades in, growing to its size from a little smaller: Material's fade
 * through, for pages that don't lie side by side or one above another. A third of a second, all
 * told.
 *
 * A page draws straight into the screen's box, not into one of its own: its dialogs and menus
 * stack with the screen's bottom bar, over it. What fades and grows is the page's content, which
 * takes the modifier [page] is given.
 */
@Composable
internal fun BoxWithConstraintsScope.TabPages(
    tab: MainTab,
    page: @Composable BoxWithConstraintsScope.(MainTab, Modifier) -> Unit,
) {
    // The page on screen, and how far the change has come, in ms: the page leaves until OutMillis,
    // when the one chosen takes its place and comes in, until ChangeMillis.
    var shown by remember { mutableStateOf(tab) }
    val time = remember { Animatable(ChangeMillis) }
    LaunchedEffect(tab) {
        if (tab == shown) {
            // Chosen again while it was leaving, it comes back; while it was coming in, it goes on.
            time.runTo(if (time.value < OutMillis) 0f else ChangeMillis)
        } else {
            when {
                // At rest, the change starts from its beginning.
                time.value == ChangeMillis -> time.snapTo(0f)
                // A page still coming in leaves the way it came.
                time.value >= OutMillis -> time.runTo(OutMillis)
            }
            time.runTo(ChangeMillis) { if (value >= OutMillis) shown = tab }
        }
    }

    // Read while drawing: the change doesn't recompose the page.
    val content = remember {
        Modifier.graphicsLayer {
            val at = time.value
            if (at < OutMillis) {
                alpha = 1f - FastOutLinearInEasing.transform(at / OutMillis)
            } else {
                val arrived = LinearOutSlowInEasing.transform((at - OutMillis) / InMillis)
                alpha = arrived
                scaleX = GrowFrom + (1f - GrowFrom) * arrived
                scaleY = scaleX
            }
        }
    }
    // The page chosen gets ready, unseen, while the one shown leaves.
    for (each in listOf(shown, tab).distinct()) {
        key(each) {
            page(each, if (each == shown) content else Unseen)
        }
    }
}

// Runs the change's clock at its own pace, forward or back: a page's easing is applied where it's
// drawn.
private suspend fun Animatable<Float, AnimationVector1D>.runTo(
    millis: Float,
    onFrame: Animatable<Float, AnimationVector1D>.() -> Unit = {},
) {
    animateTo(millis, tween(abs(millis - value).toInt(), easing = LinearEasing), block = onFrame)
}

private val Unseen = Modifier.graphicsLayer { alpha = 0f }

// The old page is gone in the first 90 ms; the new one comes in over the next 210 ms, from 92% of
// its size.
private const val OutMillis = 90f
private const val InMillis = 210f
private const val ChangeMillis = OutMillis + InMillis
private const val GrowFrom = 0.92f
