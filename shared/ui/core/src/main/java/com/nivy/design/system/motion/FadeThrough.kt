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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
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
    val change = rememberChange(target, contentKey = { it }, grow = true, slide = { _, _ -> 0 })
    // The target gets ready, unseen, while what's shown leaves.
    for (each in listOf(change.shownKey, change.targetKey).distinct()) {
        key(each) {
            content(change.latest.getValue(each), if (each == change.shownKey) change.modifier else Unseen)
        }
    }
}

/**
 * As [FadeThrough] without the growing, for content that can't be drawn twice in one place, as a
 * list's items among others that stay: the target on screen, to draw with the modifier that fades
 * it. The next target is drawn only from its turn.
 *
 * Targets with the same [contentKey] are the same content: it follows them where it is, without
 * the change. What's shown keeps drawing the last target of its own key while it leaves. A target
 * whose key is null isn't content yet, as a screen's before its first load: the first target with
 * a key takes its place at once, without the change.
 *
 * [slide] says which way a change goes when content follows other content, in time or along a
 * selector, as a later month or a longer range: 1 when the new target comes after what's shown, -1
 * when before, 0 when neither. What's shown then leaves a little toward where the change comes
 * from, and the new one comes in from where it goes.
 */
@Composable
fun <T> rememberFadeThrough(
    target: T,
    contentKey: (T) -> Any? = { it },
    slide: (from: T, to: T) -> Int = { _, _ -> 0 },
): FadingContent<T> {
    val change = rememberChange(target, contentKey, grow = false, slide)
    return FadingContent(change.latest.getValue(change.shownKey), change.modifier, change.changing)
}

/**
 * The last [state] that was whole: [isWhole] says whether this one is, given the one returned until
 * now. What a page shows while the content of another month or range is on its way.
 */
@Composable
fun <T> rememberLastWhole(state: T, isWhole: (last: T) -> Boolean): T {
    // Not a snapshot state: written as the page composes, it would have each change compose it twice.
    val last = remember { Holder(state) }
    if (isWhole(last.value)) last.value = state
    return last.value
}

private class Holder<T>(var value: T)

/**
 * What a fade through has on screen, [shown], and the [modifier] that fades what draws it. [changing]
 * from the moment a change starts until the new content is at rest, through interruptions: for what
 * would animate on its own as the content changes, as a list's rows, to hold still while the change
 * moves it as a whole. It changes only then, so reading it doesn't recompose on every frame.
 */
class FadingContent<T>(val shown: T, val modifier: Modifier, val changing: Boolean)

// A fade through as it stands: the key on screen and the target's, each one's latest target, the
// modifier that draws the change on what's shown, and whether it's changing.
private class Change<T>(
    val shownKey: Any?,
    val targetKey: Any?,
    val latest: Map<Any?, T>,
    val modifier: Modifier,
    val changing: Boolean,
)

@Composable
private fun <T> rememberChange(
    target: T,
    contentKey: (T) -> Any?,
    grow: Boolean,
    slide: (from: T, to: T) -> Int,
): Change<T> {
    val targetKey = contentKey(target)
    // The key of what's on screen, each key's latest target, and how far the change has come, in
    // ms: what's shown leaves until OutMillis, when the target takes its place and comes in, until
    // ChangeMillis.
    var shownKey by remember { mutableStateOf(targetKey) }
    // A null key isn't content yet: there's nothing to change from.
    if (shownKey == null && targetKey != null) shownKey = targetKey
    val latest = remember { mutableMapOf<Any?, T>() }
    latest[targetKey] = target
    latest.keys.retainAll(setOf(shownKey, targetKey))
    val time = remember { Animatable(ChangeMillis) }
    // Which way the change slides, as [slide] tells it: what's shown leaves the way a change from it
    // to the target goes, and the target comes in the way a change from what it takes the place of
    // goes, the two the same unless the target changed while what's shown was leaving.
    var way by remember { mutableIntStateOf(0) }
    val currentSlide by rememberUpdatedState(slide)
    // Set as a change starts and cleared once one comes to rest: a change interrupted leaves it set
    // for the one that takes over.
    var changing by remember { mutableStateOf(false) }
    LaunchedEffect(targetKey) {
        if (targetKey == shownKey) {
            // Chosen again while it was leaving, it comes back; while it was coming in, it goes on.
            time.runTo(if (time.value < OutMillis) 0f else ChangeMillis)
        } else {
            changing = true
            when {
                // At rest, the change starts from its beginning.
                time.value == ChangeMillis -> {
                    way = currentSlide(latest.getValue(shownKey), target)
                    time.snapTo(0f)
                }
                // Content still coming in leaves the way it came.
                time.value >= OutMillis -> time.runTo(OutMillis)
            }
            time.runTo(ChangeMillis) {
                if (value >= OutMillis && shownKey != targetKey) {
                    way = currentSlide(latest.getValue(shownKey), target)
                    shownKey = targetKey
                }
            }
        }
        changing = false
    }

    // Read while drawing: the change doesn't recompose the content.
    val layoutDirection = LocalLayoutDirection.current
    val modifier = remember(grow, layoutDirection) {
        Modifier.graphicsLayer {
            val at = time.value
            // What comes after lies toward the layout's end: the new content starts this far toward it.
            val toEnd = way * SlideDistance.toPx() * if (layoutDirection == LayoutDirection.Rtl) -1 else 1
            if (at < OutMillis) {
                val left = FastOutLinearInEasing.transform(at / OutMillis)
                alpha = 1f - left
                translationX = -toEnd / 2 * left
            } else {
                val arrived = LinearOutSlowInEasing.transform((at - OutMillis) / InMillis)
                alpha = arrived
                translationX = toEnd * (1f - arrived)
                if (grow) {
                    scaleX = GrowFrom + (1f - GrowFrom) * arrived
                    scaleY = scaleX
                }
            }
        }
    }
    return Change(shownKey, targetKey, latest, modifier, changing)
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

// How far from its place content that follows other content comes in; what's shown leaves half
// as far.
private val SlideDistance = 30.dp
