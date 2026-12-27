package com.nivy.onboarding.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.shapes.PillShape
import androidx.compose.material3.MaterialTheme

@Composable
fun OnboardingProgressSlider(
    selectedStep: Int,
    selectedColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until StepsCount) {
            val selected = selectedStep == i
            Line(
                width = if (selected) 48.dp else 24.dp,
                color = if (selected) selectedColor else MaterialTheme.colorScheme.surfaceVariant
            )

            if (i < StepsCount - 1) {
                Spacer(Modifier.width(24.dp))
            }
        }
    }
}

@Composable
private fun Line(
    width: Dp,
    color: Color
) {
    Spacer(
        modifier = Modifier
            .size(width = width, height = 4.dp)
            .background(color, PillShape)
    )
}

private const val StepsCount = 4
