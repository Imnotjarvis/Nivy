package com.nivy.wallet.ui.theme.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.design.system.shapes.ShapeTop

/**
 * A sheet's outline, over it, along its top and round its corners only: the sheet runs from
 * edge to edge down to the screen's bottom, so its sides and bottom lie on the screen's own edges,
 * where an outline ran into the screen's rounded corners. Goes right after the clip to [ShapeTop],
 * which cuts the stroke's outer half.
 */
internal fun Modifier.topOutline(color: Color) = drawWithContent {
    drawContent()
    clipRect(bottom = maxOf(AppCornerRadius.value.toPx(), SheetOutline.toPx())) {
        drawOutline(
            outline = ShapeTop.createOutline(size, layoutDirection, this),
            color = color,
            style = Stroke(width = SheetOutline.toPx() * 2),
        )
    }
}

internal val SheetOutline = 2.dp
