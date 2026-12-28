package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import com.nivy.design.system.glass.glass
import com.nivy.design.system.glass.glassShown
import com.nivy.design.system.glass.glassTint
import com.nivy.design.system.shapes.PillShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.shapes.outline
import com.nivy.ui.R
import androidx.compose.material3.MaterialTheme
import com.nivy.design.system.colors.readableTint

@Composable
fun CloseButton(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    CircleButton(
        modifier = modifier,
        icon = R.drawable.ic_dismiss,
        contentDescription = stringResource(R.string.close),
        onClick = onClick,
    )
}

@Composable
fun CircleButton(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    backgroundColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    clickAreaPadding: Dp = 6.dp,
    onClick: () -> Unit,
) {
    NivyIcon(
        modifier = modifier
            .clip(PillShape)
            .glass(backgroundColor, PillShape)
            .outline(2.dp, borderColor, PillShape)
            .clickable(onClick = onClick) // enlarge click area
            .padding(clickAreaPadding),
        icon = icon,
        size = IconSize.Large,
        contentDescription = contentDescription,
        tint = tint,
    )
}

@Composable
fun CircleButtonFilled(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    backgroundColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    onClick: () -> Unit,
) {
    NivyIcon(
        modifier = modifier
            .clip(PillShape)
            .glassTint(backgroundColor, PillShape)
            .clickable(onClick = onClick) // enlarge click area
            .padding(8.dp),
        icon = icon,
        size = IconSize.Large,
        contentDescription = contentDescription,
        tint = readableTint(glassShown(backgroundColor), MaterialTheme.colorScheme.onSurface),
    )
}
