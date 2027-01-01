package com.nivy.wallet.utils

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs

/** Tells each swipe to the left or the right once, as the drag gets past [sensitivity] px. */
fun Modifier.horizontalSwipeListener(
    sensitivity: Int,
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit,
): Modifier = pointerInput(Unit) {
    var dragged = 0f
    var told = false
    detectHorizontalDragGestures(
        // Anew as each drag starts: one that the phone takes away never ends.
        onDragStart = {
            dragged = 0f
            told = false
        },
        onHorizontalDrag = { _, amount ->
            dragged += amount
            if (!told && abs(dragged) > sensitivity) {
                told = true
                if (dragged > 0) onSwipeRight() else onSwipeLeft()
            }
        },
    )
}
