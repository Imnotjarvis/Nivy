package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.utils.thenIf
import androidx.compose.material3.MaterialTheme
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.glass.glassShown
import com.nivy.design.system.glass.glassTint

@Composable
fun NivyButton(
    text: String,
    modifier: Modifier = Modifier,
    backgroundColor: Color = Nivy,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge.copy(
        color = White,
        fontWeight = FontWeight.Bold
    ),
    @DrawableRes iconStart: Int? = null,
    // The icon is one picked for an account or a category, not one of the app's own.
    pickedIcon: Boolean = false,
    iconTint: Color = White,
    enabled: Boolean = true,
    wrapContentMode: Boolean = true,
    padding: Dp = 12.dp,
    iconEdgePadding: Dp = 12.dp,
    // Between the text and an end without an icon.
    textEdgePadding: Dp = 24.dp,
    shape: Shape = PillShape,
    onClick: () -> Unit
) {
    // The fill drawn, a tinted glass when glass is on: content is readable on what it shows, also
    // on a disabled button's grey.
    val drawn = if (enabled) backgroundColor else MaterialTheme.colorScheme.onSurfaceVariant
    val fill = glassShown(drawn)
    Row(
        modifier = modifier
            .clip(shape)
            .glassTint(drawn, shape)
            .clickable(onClick = onClick, enabled = enabled),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (iconStart != null) {
            IconStart(
                icon = iconStart,
                picked = pickedIcon,
                tint = readableTint(fill, iconTint),
                iconEdgePadding = iconEdgePadding,
            )
        } else {
            Spacer(modifier = Modifier.width(textEdgePadding))
        }

        if (!wrapContentMode) {
            Spacer(modifier = Modifier.weight(1f))
        }

        Text(
            modifier = Modifier
                // The end keeps its room where the text goes on onto a second line.
                .thenIf(wrapContentMode) { weight(1f, fill = false) }
                .padding(vertical = padding),
            text = text,
            style = textStyle.copy(color = readableTint(fill, textStyle.color))
        )

        if (!wrapContentMode) {
            Spacer(modifier = Modifier.weight(1f))
        }

        if (iconStart != null && !wrapContentMode) {
            // As wide as the icon at the start, so the text is in the middle.
            IconStart(
                icon = iconStart,
                picked = pickedIcon,
                tint = Color.Transparent,
                iconEdgePadding = iconEdgePadding,
            )
        } else {
            Spacer(modifier = Modifier.width(textEdgePadding))
        }
    }
}

@Composable
private fun IconStart(
    iconEdgePadding: Dp,
    icon: Int,
    picked: Boolean,
    tint: Color,
) {
    Spacer(modifier = Modifier.width(iconEdgePadding))

    if (picked) {
        Icon(painter = painterResource(id = icon), contentDescription = null, tint = tint)
    } else {
        NivyIcon(icon = icon, tint = tint)
    }

    Spacer(modifier = Modifier.width(4.dp))
}
