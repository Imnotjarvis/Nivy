package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.utils.thenIf
import com.nivy.wallet.NivyComponentPreview
import com.nivy.ui.R
import com.nivy.design.system.colors.Green
import com.nivy.design.system.shapes.PillShape
import androidx.compose.material3.MaterialTheme

@Composable
fun NivyOutlinedButton(
    text: String,
    @DrawableRes iconStart: Int?,
    modifier: Modifier = Modifier,
    solidBackground: Boolean = false,
    minWidth: Dp = Dp.Unspecified,
    minHeight: Dp = Dp.Unspecified,
    iconTint: Color = MaterialTheme.colorScheme.onSurface,
    borderColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    padding: Dp = 12.dp,
    // A × at the end, read as [clearLabel], when there's something to clear.
    onClear: (() -> Unit)? = null,
    clearLabel: String? = null,
    shape: Shape = PillShape,
    onClick: () -> Unit,
) {
    val pure = MaterialTheme.colorScheme.surface
    Row(
        modifier = modifier
            .clip(shape)
            .defaultMinSize(minWidth, minHeight)
            .border(2.dp, borderColor, shape)
            .thenIf(solidBackground) {
                background(pure, shape)
            }
            .clickable(
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (iconStart != null) {
            Spacer(Modifier.width(12.dp))

            NivyIcon(
                icon = iconStart,
                tint = iconTint,
            )
            Spacer(Modifier.width(4.dp))
        } else {
            Spacer(Modifier.width(24.dp))
        }

        Text(
            // The room at the end is the text's own, so a text on more than one line keeps it too.
            modifier = Modifier.padding(
                start = 4.dp,
                top = padding,
                end = if (onClear == null) 28.dp else 4.dp,
                bottom = padding,
            ),
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = textColor,
                fontWeight = FontWeight.Bold
            ),
        )

        if (onClear != null) {
            ClearIcon(onClear = onClear, label = clearLabel, tint = iconTint)
        }
    }
}

/**
 * A ×, a tap of its own in a button whose other taps are the button's: wide, and no taller than its
 * icon, so the button keeps the height its text gives it. A height in [modifier] makes its tap taller,
 * where there's the room, and leaves the icon as it is.
 */
@Composable
internal fun ClearIcon(
    onClear: () -> Unit,
    label: String?,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    NivyIcon(
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClear)
            .padding(horizontal = 12.dp),
        icon = R.drawable.ic_dismiss,
        tint = tint,
        contentDescription = label,
    )
}

@Composable
fun NivyOutlinedButtonFillMaxWidth(
    text: String,
    @DrawableRes iconStart: Int?,
    modifier: Modifier = Modifier,
    solidBackground: Boolean = false,
    iconTint: Color = MaterialTheme.colorScheme.onSurface,
    borderColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    padding: Dp = 16.dp,
    onClick: () -> Unit,
) {
    val pure = MaterialTheme.colorScheme.surface
    val rFull = PillShape
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(PillShape)
            .border(2.dp, borderColor, PillShape)
            .thenIf(solidBackground) {
                background(pure, rFull)
            }
            .clickable(
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconStart != null) {
            Spacer(Modifier.width(12.dp))

            NivyIcon(
                icon = iconStart,
                tint = iconTint,
            )
        }

        Spacer(Modifier.weight(1f))

        Text(
            modifier = Modifier.padding(vertical = padding),
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = textColor,
                fontWeight = FontWeight.Bold
            ),
        )

        Spacer(Modifier.weight(1f))

        if (iconStart != null) {
            Spacer(Modifier.width(12.dp))

            NivyIcon(
                icon = iconStart,
                tint = Color.Transparent,
            )
        }
    }
}

@Preview
@Composable
private fun Preview_FillMaxWidth() {
    NivyComponentPreview {
        NivyOutlinedButtonFillMaxWidth(
            modifier = Modifier.padding(horizontal = 16.dp),
            text = "Import backup file",
            iconStart = R.drawable.ic_export_csv,
            textColor = Green,
            iconTint = Green,
        ) {}
    }
}
