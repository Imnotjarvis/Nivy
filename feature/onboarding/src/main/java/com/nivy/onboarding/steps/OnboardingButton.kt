package com.nivy.onboarding.steps

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.ui.R
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.colors.White
import com.nivy.design.system.shapes.PillShape
import com.nivy.wallet.ui.theme.components.NivyIcon
import androidx.compose.material3.MaterialTheme

@Composable
internal fun OnboardingButton(
    text: String,
    textColor: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    hasNext: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(PillShape)
            .background(
                color = backgroundColor,
                shape = PillShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            modifier = Modifier.padding(vertical = 16.dp),
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = readableTint(backgroundColor, textColor),
                fontWeight = FontWeight.Bold
            )
        )

        if (hasNext) {
            NivyIcon(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(vertical = 8.dp)
                    .padding(end = 24.dp),
                icon = R.drawable.ic_arrow_right,
                tint = readableTint(backgroundColor, White),
            )
        }
    }
}
