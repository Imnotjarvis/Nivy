package com.nivy.wallet.ui.theme.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.navigation.BackPreview

/**
 * Draws a dialog back while Back is held, its sheet and its actions together, as Material's own sheet
 * does: 48 dp narrower, and its top 24 dp lower. The sheet is the last [sheetHeight] of the dialog,
 * which fills the screen. Its color goes on down to the screen's bottom, and so does [edge], along its
 * sides: in dark, where they part it from the page it covers as [topOutline] does.
 */
internal fun Modifier.sheetBack(preview: BackPreview, sheetHeight: () -> Int, fill: Color, edge: Color?) =
    graphicsLayer {
        val back = preview.progress
        val scale = 1f - back * HeldBackNarrower.toPx() / size.width
        scaleX = scale
        scaleY = scale
        transformOrigin = TransformOrigin(pivotFractionX = 0.5f, pivotFractionY = 1f - sheetHeight() / size.height)
        translationY = back * HeldBackLower.toPx()
    }.drawWithContent {
        if (preview.progress == 0f) {
            drawContent()
            return@drawWithContent
        }
        // On past the screen's bottom, which cuts them; the sheet covers where the fill starts.
        val sheetTop = size.height - sheetHeight()
        drawRect(fill, topLeft = Offset(0f, sheetTop + sheetHeight() / 2), size = size)
        drawContent()
        if (edge != null) {
            val sidesTop = sheetTop + (AppCornerRadius.value.toPx() - 1f).coerceAtLeast(0f)
            val side = Size(SheetOutline.toPx(), size.height * 2)
            drawRect(edge, topLeft = Offset(0f, sidesTop), size = side)
            drawRect(edge, topLeft = Offset(size.width - side.width, sidesTop), size = side)
        }
    }

private val HeldBackNarrower = 48.dp
private val HeldBackLower = 24.dp
