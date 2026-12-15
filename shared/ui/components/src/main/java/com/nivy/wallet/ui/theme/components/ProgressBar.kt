package com.nivy.wallet.ui.theme.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nivy.wallet.NivyComponentPreview
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import androidx.compose.material3.MaterialTheme
import com.nivy.design.system.motion.appearTween

/**
 * How much of something is done, [percent] of the bar filled, in the accent at every level: a loan
 * 15% repaid is on track, not in danger. When it changes, the fill glides to its new length, drawn
 * at it the first time.
 */
@Composable
fun ProgressBar(
    percent: Double,
    modifier: Modifier = Modifier,
    notFilledColor: Color = MaterialTheme.colorScheme.surface,
) {
    val filled by animateFloatAsState(percent.toFloat(), appearTween(), label = "progress")
    val color = Nivy
    Spacer(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(notFilledColor)
            // Read while drawing: the glide doesn't recompose the bar.
            .drawBehind {
                drawRect(color = color, size = size.copy(width = size.width * filled))
            },
    )
}

@Preview
@Composable
private fun Preview() {
    NivyComponentPreview {
        ProgressBar(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .padding(horizontal = 16.dp),
            notFilledColor = Gray,
            percent = 0.6
        )
    }
}
