package com.nivy.design.system.shapes

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

/**
 * The one outline of whatever can be tapped and isn't filled: a button, a chip, a choice that isn't
 * chosen, a search bar. In the panels' color it's faint, as what it holds says what it is: its
 * words, its icon, the tick of the chosen one beside it. On a panel or a colored header it wouldn't
 * show, so a button there is filled with the page's color (`surface`) instead, with no outline.
 */
val SoftOutline: BorderStroke
    @Composable
    @ReadOnlyComposable
    get() = BorderStroke(2.dp, MaterialTheme.colorScheme.surfaceVariant)

/**
 * An [outline] just inside [shape]'s edge, over what's in it. In place of Compose's `border`, which
 * draws the app's corners through a bitmap as big as the block, made again each time it's drawn.
 */
fun Modifier.outline(outline: BorderStroke, shape: Shape) = drawWithCache {
    val width = ceil(outline.width.toPx())
    val line = shape.outlineInside(width / 2, size, layoutDirection, this)
    val stroke = Stroke(width)
    onDrawWithContent {
        drawContent()
        translate(width / 2, width / 2) { drawOutline(line, outline.brush, style = stroke) }
    }
}

/** An outline [width] wide in [color], just inside [shape]'s edge, over what's in it. */
fun Modifier.outline(width: Dp, color: Color, shape: Shape) = outline(BorderStroke(width, color), shape)
