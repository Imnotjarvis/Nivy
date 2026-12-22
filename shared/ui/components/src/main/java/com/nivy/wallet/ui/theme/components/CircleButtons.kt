package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import com.nivy.design.system.shapes.PillShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.wallet.NivyComponentPreview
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
    tint: Color? = MaterialTheme.colorScheme.onSurface,
    clickAreaPadding: Dp = 6.dp,
    onClick: () -> Unit,
) {
    Icon(
        modifier = modifier
            .clip(PillShape)
            .background(backgroundColor, PillShape)
            .border(2.dp, borderColor, PillShape)
            .clickable(onClick = onClick) // enlarge click area
            .padding(clickAreaPadding),
        painter = painterResource(id = icon),
        contentDescription = contentDescription,
        tint = tint ?: Color.Unspecified,
    )
}

@Composable
fun CircleButtonFilled(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    backgroundColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    tint: Color? = MaterialTheme.colorScheme.onSurface,
    clickAreaPadding: Dp = 8.dp,
    onClick: () -> Unit,
) {
    Icon(
        modifier = modifier
            .clip(PillShape)
            .background(backgroundColor, PillShape)
            .clickable(onClick = onClick) // enlarge click area
            .padding(clickAreaPadding),
        painter = painterResource(id = icon),
        contentDescription = contentDescription,
        tint = tint?.let { readableTint(backgroundColor, it) } ?: Color.Unspecified,
    )
}

@Composable
fun BackButton(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    CircleButton(
        modifier = modifier,
        icon = R.drawable.ic_back,
        contentDescription = stringResource(R.string.back),
        onClick = onClick,
    )
}

@Preview
@Composable
private fun PreviewCloseButton() {
    NivyComponentPreview {
        CloseButton {
        }
    }
}

@Preview
@Composable
private fun PreviewBackButton() {
    NivyComponentPreview {
        BackButton {
        }
    }
}

@Preview
@Composable
private fun PreviewCircleButtonFilled() {
    NivyComponentPreview {
        CircleButtonFilled(
            icon = R.drawable.ic_sort_by_alpha_24,
            onClick = {},
            clickAreaPadding = 12.dp,
        )
    }
}
