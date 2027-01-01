package com.nivy.wallet.ui.theme.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.motion.appearTween
import com.nivy.wallet.ui.component.lightFilled
import com.nivy.wallet.ui.component.roundBar

/**
 * How much of something is done, a [fraction] of the bar filled, from 0 to 1, in the accent at every
 * level, as a loan 15% repaid is on track, not in danger, or in the [color] of what it's of; and
 * light-filled on to [likely] when there's one ([lightFilled]), as what's likely isn't final yet. 12 dp
 * tall with round ends, as a budget's bar is, on a [track]: the page's color in a panel, the panels' on
 * the page. When it changes, the fill glides to its new length, drawn at it the first time.
 */
@Composable
fun ProgressBar(
    fraction: Double,
    modifier: Modifier = Modifier,
    color: Color = Nivy,
    track: Color = MaterialTheme.colorScheme.surface,
    likely: Double? = null,
) {
    val filled by animateFloatAsState(share(fraction), appearTween(), label = "progress")
    val light by animateFloatAsState(share(likely ?: fraction), appearTween(), label = "likely")
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(12.dp)
    ) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(track, size = size, cornerRadius = radius)
        // Read while drawing: the glide doesn't recompose the bar. Drawn from the left, and mirrored
        // right to left, so it fills from the start edge.
        scale(scaleX = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, scaleY = 1f) {
            if (likely != null && light > 0f) {
                lightFilled(roundBar(Offset.Zero, Size(size.width * light, size.height), size.height / 2), color)
            }
            drawRoundRect(color, size = Size(size.width * filled, size.height), cornerRadius = radius)
        }
    }
}

private fun share(of: Double): Float = of.toFloat().coerceIn(0f, 1f)
