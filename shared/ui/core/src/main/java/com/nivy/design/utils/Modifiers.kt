package com.nivy.design.utils

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import com.nivy.design.system.shapes.ShapeTop
import com.nivy.design.system.shapes.cornerReach

// Swallows clicks so they don't reach what's underneath (e.g. behind a modal).
fun Modifier.consumeClicks(interactionSource: MutableInteractionSource) =
    clickableNoIndication(interactionSource) {
        // consume click
    }

// Keeps every touch from what it's on (e.g. a screen or a dialog that's leaving).
fun Modifier.blockTouches() = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
}

// Keeps the touches before [time], on the clock they're timed by (uptimeMillis), from what it's on.
fun Modifier.blockTouchesBefore(time: Long) = pointerInput(time) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial).changes.forEach { if (it.uptimeMillis < time) it.consume() }
        }
    }
}

/**
 * A card's outline drawn behind its content, so a colored header covers it and it frames only
 * the rest of the card. Goes right after the card's clip to [shape], which cuts the outer half of
 * the stroke: [width] of it shows inside the edge.
 */
fun Modifier.outlineBehind(width: Dp, color: Color, shape: Shape) = drawBehind {
    drawOutline(
        outline = shape.createOutline(size, layoutDirection, this),
        color = color,
        style = Stroke(width = width.toPx() * 2),
    )
}

/**
 * [color] under the app's top corners ([ShapeTop]), their curve whole however short the block is: the
 * top of a list, under its header, whose next item carries the color on.
 */
fun Modifier.roundedTop(color: Color): Modifier {
    val shape = ShapeTop
    val reach = cornerReach()
    return drawWithCache {
        val room = Size(size.width, maxOf(size.height, reach.toPx()))
        val outline = shape.createOutline(room, layoutDirection, this)
        onDrawBehind { clipRect { drawOutline(outline, color) } }
    }
}
