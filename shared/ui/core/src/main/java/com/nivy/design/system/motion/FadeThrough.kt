package com.nivy.design.system.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.abs

/**
 * [target] as [content] draws it. When it changes, what's shown fades out first, then the new one
 * fades in, growing to its size from a little smaller: Material's fade through, for content that
 * takes another's place, as the main screen's pages do. A fifth of a second, all told.
 *
 * Nothing is drawn around [content]: it's called where this is, for what's shown and, unseen until
 * its turn, for what comes next, and it gives the modifier it gets to what it draws. What it
 * opens over the screen, a dialog or a menu, isn't part of the change and stacks with what the
 * caller draws.
 */
@Composable
fun <T> FadeThrough(
    target: T,
    content: @Composable (shown: T, modifier: Modifier) -> Unit,
) {
    val fading = rememberFading(target, grow = true)
    // The target gets ready, unseen, while what's shown leaves.
    for (each in listOf(fading.shown, target).distinct()) {
        key(each) {
            content(each, if (each == fading.shown) fading.modifier else Unseen)
        }
    }
}

/**
 * As [FadeThrough] without the growing, for content that can't be drawn twice in one place, as a
 * header's title: the target on screen, to draw with the modifier that fades it. The next target is
 * drawn only from its turn.
 */
@Composable
fun <T> rememberFadeThrough(target: T): FadingContent<T> = rememberFading(target, grow = false)

/** What a fade through has on screen, [shown], and the [modifier] that fades what draws it. */
class FadingContent<T>(val shown: T, val modifier: Modifier)

@Composable
private fun <T> rememberFading(target: T, grow: Boolean): FadingContent<T> {
    // What's on screen, and how far the change has come, in ms: what's shown leaves until OutMillis,
    // when the target takes its place and comes in, until ChangeMillis.
    var shown by remember { mutableStateOf(target) }
    val time = remember { Animatable(ChangeMillis) }
    LaunchedEffect(target) {
        if (target == shown) {
            // Chosen again while it was leaving, it comes back; while it was coming in, it goes on.
            time.runTo(if (time.value < OutMillis) 0f else ChangeMillis)
        } else {
            when {
                // At rest, the change starts from its beginning.
                time.value == ChangeMillis -> time.snapTo(0f)
                // Content still coming in leaves the way it came.
                time.value >= OutMillis -> time.runTo(OutMillis)
            }
            time.runTo(ChangeMillis) {
                if (value >= OutMillis) shown = target
            }
        }
    }

    // Read while drawing: the change doesn't recompose the content.
    val modifier = remember(grow) {
        Modifier.graphicsLayer {
            val at = time.value
            if (at < OutMillis) {
                alpha = 1f - FastOutLinearInEasing.transform(at / OutMillis)
            } else {
                val arrived = LinearOutSlowInEasing.transform((at - OutMillis) / InMillis)
                alpha = arrived
                if (grow) {
                    scaleX = GrowFrom + (1f - GrowFrom) * arrived
                    scaleY = scaleX
                }
            }
        }
    }
    return FadingContent(shown, modifier)
}

// Runs the change's clock at its own pace, forward or back: the content's easing is applied where
// it's drawn.
private suspend fun Animatable<Float, AnimationVector1D>.runTo(
    millis: Float,
    onFrame: Animatable<Float, AnimationVector1D>.() -> Unit = {},
) {
    animateTo(millis, tween(abs(millis - value).toInt(), easing = LinearEasing), block = onFrame)
}

private val Unseen = Modifier.graphicsLayer { alpha = 0f }

// What's shown is gone in the first 60 ms; the new content comes in over the next 140 ms, from 92%
// of its size where it grows.
private const val OutMillis = 60f
private const val InMillis = 140f
private const val ChangeMillis = OutMillis + InMillis
private const val GrowFrom = 0.92f
