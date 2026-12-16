package com.nivy.wallet.ui.theme.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.motion.appearTween
import com.nivy.wallet.NivyComponentPreview

/**
 * How much of something is done, [percent] of the bar filled, in the accent at every level: a loan
 * 15% repaid is on track, not in danger. 12 dp tall with round ends, as a budget's bar is, on a
 * track of [notFilledColor]: the page's color in a panel, the panels' on the page. When it changes,
 * the fill glides to its new length, drawn at it the first time.
 */
@Composable
fun ProgressBar(
    percent: Double,
    modifier: Modifier = Modifier,
    notFilledColor: Color = MaterialTheme.colorScheme.surface,
) {
    val filled by animateFloatAsState(percent.toFloat().coerceIn(0f, 1f), appearTween(), label = "progress")
    val color = Nivy
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(12.dp)
    ) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(notFilledColor, size = size, cornerRadius = radius)
        // Read while drawing: the glide doesn't recompose the bar. Drawn from the left, and mirrored
        // right to left, so it fills from the start edge.
        scale(scaleX = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, scaleY = 1f) {
            drawRoundRect(color, size = Size(size.width * filled, size.height), cornerRadius = radius)
        }
    }
}

@Preview
@Composable
private fun Preview() {
    NivyComponentPreview {
        ProgressBar(
            modifier = Modifier.padding(horizontal = 16.dp),
            notFilledColor = Gray,
            percent = 0.6
        )
    }
}
