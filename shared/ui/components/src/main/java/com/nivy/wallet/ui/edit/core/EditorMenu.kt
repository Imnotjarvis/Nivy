package com.nivy.wallet.ui.edit.core

import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** An item of an editor's menu: its [icon], one of the app's own, large, then its text. */
@Composable
fun EditorMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    DropdownMenuItem(
        // Measured to its items' text alone, a menu comes out a hair short of the longest and breaks
        // it on two lines, so every editor's menu is this wide.
        modifier = modifier.widthIn(min = MenuWidth),
        text = {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        },
        leadingIcon = icon,
        onClick = onClick,
    )
}

private val MenuWidth = 288.dp
