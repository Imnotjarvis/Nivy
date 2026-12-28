package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.glass.glassShown
import com.nivy.design.system.glass.glassTint
import com.nivy.design.system.shapes.PillShape

@Composable
fun NivyCircleButton(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    backgroundPadding: Dp = 0.dp,
    backgroundColor: Color = Nivy,
    tint: Color = White,
    enabled: Boolean = true,
    contentDescription: String? = null,
    shape: Shape = PillShape,
    onClick: () -> Unit
) {
    // The fill drawn, a tinted glass when glass is on: the icon is readable on what it shows, also
    // on a disabled button's grey.
    val drawn = if (enabled) backgroundColor else MaterialTheme.colorScheme.onSurfaceVariant
    val fill = glassShown(drawn)
    NivyIcon(
        modifier = modifier
            .clip(shape)
            .glassTint(drawn, shape)
            .clickable(onClick = onClick, enabled = enabled, role = Role.Button)
            .padding(all = backgroundPadding),
        icon = icon,
        size = IconSize.Large,
        tint = readableTint(fill, tint),
        contentDescription = contentDescription
    )
}
