package com.nivy.wallet.utils

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs

@Immutable
data class SwipeListenerState(
    val swipeOffset: Float,
    val gestureConsumed: Boolean,
)

private val NoDrag = SwipeListenerState(swipeOffset = 0f, gestureConsumed = false)

@Composable
fun rememberSwipeListenerState(): MutableState<SwipeListenerState> = remember { mutableStateOf(NoDrag) }

/**
 * sensitivity - the lower the number, the higher the sensitivity
 */
fun Modifier.verticalSwipeListener(
    sensitivity: Int,
    state: MutableState<SwipeListenerState>,
    onSwipeUp: () -> Unit = {},
    onSwipeDown: () -> Unit = {}
): Modifier = pointerInput(Unit) {
    detectVerticalDragGestures(
        onDragEnd = { state.value = NoDrag },
        onVerticalDrag = { _, dragAmount -> state.drag(dragAmount, sensitivity, onSwipeUp, onSwipeDown) },
    )
}

/**
 * sensitivity - the lower the number, the higher the sensitivity
 */
fun Modifier.horizontalSwipeListener(
    sensitivity: Int,
    state: MutableState<SwipeListenerState>,
    onSwipeLeft: () -> Unit = {},
    onSwipeRight: () -> Unit = {}
): Modifier = pointerInput(Unit) {
    detectHorizontalDragGestures(
        onDragEnd = { state.value = NoDrag },
        onHorizontalDrag = { _, dragAmount -> state.drag(dragAmount, sensitivity, onSwipeLeft, onSwipeRight) },
    )
}

// A swipe is told once, when the drag gets past [sensitivity]; [amount] is above 0 down or to the right.
private fun MutableState<SwipeListenerState>.drag(
    amount: Float,
    sensitivity: Int,
    onSwipeUpOrLeft: () -> Unit,
    onSwipeDownOrRight: () -> Unit,
) {
    val swipeOffset = value.swipeOffset + amount
    val swiped = abs(swipeOffset) > sensitivity
    if (swiped && !value.gestureConsumed) {
        if (swipeOffset > 0) onSwipeDownOrRight() else onSwipeUpOrLeft()
    }
    value = SwipeListenerState(swipeOffset, gestureConsumed = value.gestureConsumed || swiped)
}
