package com.nivy.transaction

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.sharp.CopyAll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.data.model.CreditCard
import com.nivy.design.system.colors.Gray
import com.nivy.ui.R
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

/** A menu of the editor's, as the budget's: in the medium shape, on the surface. */
@Composable
internal fun EditorDropdown(expanded: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.medium,
        containerColor = MaterialTheme.colorScheme.surface,
        content = content,
    )
}

/** The toolbar menu's items, each closing it. */
@Composable
internal fun EditorMenuItems(actions: ImmutableList<EditorAction>, onAction: (EditorAction) -> Unit) {
    actions.forEach { action ->
        when (action) {
            EditorAction.Duplicate -> MenuItem(
                text = stringResource(R.string.duplicate),
                modifier = Modifier.testTag("duplicate_button"),
                onClick = { onAction(action) },
            ) {
                // Material's icon fills its box, the app's leave a margin: smaller, it looks as big.
                Box(Modifier.size(MenuIconSize), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Sharp.CopyAll,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            EditorAction.Repeat -> MenuItem(
                text = stringResource(R.string.repeat_as_planned_payment),
                modifier = Modifier.testTag("repeat_as_planned_payment"),
                onClick = { onAction(action) },
            ) {
                NivyIcon(icon = R.drawable.ic_planned_payments, modifier = Modifier.size(MenuIconSize))
            }

            EditorAction.QuickAdd -> MenuItem(
                text = stringResource(R.string.save_as_quick_add),
                modifier = Modifier.testTag("save_as_quick_add"),
                onClick = { onAction(action) },
            ) {
                NivyIcon(icon = R.drawable.ic_plus, modifier = Modifier.size(MenuIconSize))
            }

            EditorAction.PlanIt -> MenuItem(
                text = stringResource(R.string.add_planned_date_payment),
                onClick = { onAction(action) },
            ) {
                NivyIcon(icon = R.drawable.ic_planned_payments, modifier = Modifier.size(MenuIconSize))
            }
        }
    }
}

/**
 * The card menu's items: "Debit" and each of the [cards], the [selected] one checked, each choosing
 * and closing; with a [chargeDate], the charge moved a month earlier or later, the menu kept open.
 */
@Composable
internal fun CardMenuItems(
    cards: ImmutableList<CreditCard>,
    selected: CreditCard?,
    hasChargeDate: Boolean,
    canMoveEarlier: Boolean,
    onSelect: (CreditCard?) -> Unit,
    onMove: (months: Int) -> Unit,
) {
    (listOf(null) + cards).forEach { card ->
        val chosen = card?.id == selected?.id
        MenuItem(
            text = card?.name?.value ?: stringResource(R.string.card_choice_debit),
            weight = if (chosen) FontWeight.ExtraBold else FontWeight.SemiBold,
            onClick = { onSelect(card) },
        ) {
            // Every item the same height, the chosen one checked.
            Box(Modifier.size(MenuIconSize)) {
                if (chosen) NivyIcon(icon = R.drawable.ic_check, modifier = Modifier.size(MenuIconSize))
            }
        }
    }
    if (hasChargeDate) {
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 4.dp),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.surfaceVariant,
        )
        MenuItem(
            text = stringResource(R.string.charge_earlier),
            modifier = Modifier.testTag("transaction_charge_earlier"),
            enabled = canMoveEarlier,
            onClick = { onMove(-1) },
        ) {
            NivyIcon(
                modifier = Modifier
                    .size(MenuIconSize)
                    .rotate(HalfTurn),
                icon = R.drawable.ic_arrow_right,
                tint = if (canMoveEarlier) MaterialTheme.colorScheme.onSurface else Gray,
            )
        }
        MenuItem(
            text = stringResource(R.string.charge_later),
            modifier = Modifier.testTag("transaction_charge_later"),
            onClick = { onMove(1) },
        ) {
            NivyIcon(icon = R.drawable.ic_arrow_right, modifier = Modifier.size(MenuIconSize))
        }
    }
}

@Composable
private fun MenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    weight: FontWeight = FontWeight.SemiBold,
    icon: @Composable () -> Unit,
) {
    DropdownMenuItem(
        // Measured to its items' text alone, the menu comes out a hair short of the longest and
        // breaks it on two lines: this is room for "Charge a month earlier" on one.
        modifier = modifier.widthIn(min = MenuWidth),
        text = {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else Gray,
                    fontWeight = weight,
                ),
            )
        },
        leadingIcon = icon,
        enabled = enabled,
        onClick = onClick,
    )
}

private const val HalfTurn = 180f

private val MenuWidth = 288.dp

// The app's icons' own size: every item's text starts in line.
private val MenuIconSize = 32.dp
