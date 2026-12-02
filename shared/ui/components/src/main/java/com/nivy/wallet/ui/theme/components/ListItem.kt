package com.nivy.wallet.ui.theme.components

import com.nivy.design.system.colors.tinted
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.shapes.PillShape
import androidx.compose.material3.MaterialTheme

@Composable
fun ListItem(
    icon: String?,
    @DrawableRes defaultIcon: Int,
    text: String,
    selectedColor: Color?,
    modifier: Modifier = Modifier,
    onClick: (selected: Boolean) -> Unit
) {
    // Picked, a light tint of its color, its name and icon in a deeper shade of it.
    val tinted = selectedColor?.tinted(MaterialTheme.colorScheme.surface)
    val textColor = tinted?.content ?: MaterialTheme.colorScheme.onSurface

    val medium = MaterialTheme.colorScheme.surfaceVariant
    val rFull = PillShape

    Row(
        modifier = modifier
            .clip(PillShape)
            .then(if (tinted != null) Modifier.background(tinted.fill, rFull) else Modifier.border(2.dp, medium, rFull))
            .clickable(
                onClick = {
                    onClick(selectedColor != null)
                }
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(12.dp))

        ItemIconSDefaultIcon(
            iconName = icon,
            defaultIcon = defaultIcon,
            tint = textColor
        )

        Spacer(Modifier.width(4.dp))

        Text(
            modifier = Modifier.padding(vertical = 12.dp),
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = textColor,
                fontWeight = FontWeight.ExtraBold
            )
        )

        Spacer(Modifier.width(24.dp))
    }

    Spacer(Modifier.width(12.dp))
}
