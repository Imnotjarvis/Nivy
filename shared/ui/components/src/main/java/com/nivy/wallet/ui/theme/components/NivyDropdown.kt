package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nivy.design.system.colors.isLight

/**
 * A menu that opens at its button, as an editor's and a budget's: in the medium shape, on the
 * surface. In dark, where the page under it is the same black, it has the floating blocks' edge.
 */
@Composable
fun NivyDropdown(
    expanded: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        containerColor = colors.surface,
        border = if (colors.isLight()) null else BorderStroke(FloatingBlockEdge, colors.surfaceVariant),
        content = content,
    )
}
