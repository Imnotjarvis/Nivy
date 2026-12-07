package com.nivy.transaction

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.sharp.CopyAll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.ui.R
import com.nivy.wallet.ui.edit.core.EditorDropdown
import com.nivy.wallet.ui.edit.core.EditorMenuIconSize
import com.nivy.wallet.ui.edit.core.EditorMenuItem
import com.nivy.wallet.ui.theme.components.CircleButton
import com.nivy.wallet.ui.theme.components.NivyIcon
import kotlinx.collections.immutable.ImmutableList

/** The toolbar's ⋮, opening a menu of [actions], as the budget's menu is drawn. */
@Composable
internal fun EditorMenu(actions: ImmutableList<EditorAction>, onAction: (EditorAction) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        CircleButton(
            modifier = Modifier
                .size(48.dp)
                .testTag("editor_menu"),
            icon = R.drawable.ic_more_vertical,
            contentDescription = stringResource(R.string.more_options),
        ) {
            expanded = true
        }

        EditorDropdown(expanded = expanded, onDismiss = { expanded = false }) {
            EditorMenuItems(actions) {
                expanded = false
                onAction(it)
            }
        }
    }
}

/** The toolbar menu's items, each closing it. */
@Composable
internal fun EditorMenuItems(actions: ImmutableList<EditorAction>, onAction: (EditorAction) -> Unit) {
    actions.forEach { action ->
        when (action) {
            EditorAction.Duplicate -> EditorMenuItem(
                text = stringResource(R.string.duplicate),
                modifier = Modifier.testTag("duplicate_button"),
                onClick = { onAction(action) },
            ) {
                // Material's icon fills its box, the app's leave a margin: smaller, it looks as big.
                Box(Modifier.size(EditorMenuIconSize), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Sharp.CopyAll,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            EditorAction.Repeat -> EditorMenuItem(
                text = stringResource(R.string.repeat_as_planned_payment),
                modifier = Modifier.testTag("repeat_as_planned_payment"),
                onClick = { onAction(action) },
            ) {
                NivyIcon(icon = R.drawable.ic_planned_payments, modifier = Modifier.size(EditorMenuIconSize))
            }

            EditorAction.QuickAdd -> EditorMenuItem(
                text = stringResource(R.string.save_as_quick_add),
                modifier = Modifier.testTag("save_as_quick_add"),
                onClick = { onAction(action) },
            ) {
                NivyIcon(icon = R.drawable.ic_plus, modifier = Modifier.size(EditorMenuIconSize))
            }

            EditorAction.PlanIt -> EditorMenuItem(
                text = stringResource(R.string.add_planned_date_payment),
                onClick = { onAction(action) },
            ) {
                NivyIcon(icon = R.drawable.ic_planned_payments, modifier = Modifier.size(EditorMenuIconSize))
            }
        }
    }
}
