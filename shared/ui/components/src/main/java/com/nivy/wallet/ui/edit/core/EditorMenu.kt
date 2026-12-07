package com.nivy.wallet.ui.edit.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.data.model.CreditCard
import com.nivy.design.system.colors.Gray
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.NivyIcon
import kotlinx.collections.immutable.ImmutableList

/** A menu of an editor's, as the budget's: in the medium shape, on the surface. */
@Composable
fun EditorDropdown(
    expanded: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        containerColor = MaterialTheme.colorScheme.surface,
        content = content,
    )
}

/**
 * The card menu's items: "Debit" and each of the [cards], the [selected] one checked, each choosing
 * and closing; with a charge date, the charge moved a month earlier or later, the menu kept open.
 */
@Composable
fun CardMenuItems(
    cards: ImmutableList<CreditCard>,
    selected: CreditCard?,
    onSelect: (CreditCard?) -> Unit,
    modifier: Modifier = Modifier,
    hasChargeDate: Boolean = false,
    canMoveEarlier: Boolean = false,
    onMove: (months: Int) -> Unit = {},
) {
    Column(modifier) {
        CardItems(cards = cards, selected = selected, onSelect = onSelect)
        if (hasChargeDate) ChargeItems(canMoveEarlier = canMoveEarlier, onMove = onMove)
    }
}

@Composable
private fun CardItems(cards: ImmutableList<CreditCard>, selected: CreditCard?, onSelect: (CreditCard?) -> Unit) {
    (listOf(null) + cards).forEach { card ->
        val chosen = card?.id == selected?.id
        EditorMenuItem(
            text = card?.name?.value ?: stringResource(R.string.card_choice_debit),
            weight = if (chosen) FontWeight.ExtraBold else FontWeight.SemiBold,
            onClick = { onSelect(card) },
        ) {
            // Every item the same height, the chosen one checked.
            Box(Modifier.size(EditorMenuIconSize)) {
                if (chosen) NivyIcon(icon = R.drawable.ic_check, modifier = Modifier.size(EditorMenuIconSize))
            }
        }
    }
}

@Composable
private fun ChargeItems(canMoveEarlier: Boolean, onMove: (months: Int) -> Unit) {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 4.dp),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.surfaceVariant,
    )
    EditorMenuItem(
        text = stringResource(R.string.charge_earlier),
        modifier = Modifier.testTag("transaction_charge_earlier"),
        enabled = canMoveEarlier,
        onClick = { onMove(-1) },
    ) {
        NivyIcon(
            modifier = Modifier
                .size(EditorMenuIconSize)
                .rotate(HalfTurn),
            icon = R.drawable.ic_arrow_right,
            tint = if (canMoveEarlier) MaterialTheme.colorScheme.onSurface else Gray,
        )
    }
    EditorMenuItem(
        text = stringResource(R.string.charge_later),
        modifier = Modifier.testTag("transaction_charge_later"),
        onClick = { onMove(1) },
    ) {
        NivyIcon(icon = R.drawable.ic_arrow_right, modifier = Modifier.size(EditorMenuIconSize))
    }
}

/** An item of an editor's menu: its [icon], in [EditorMenuIconSize], then its text. */
@Composable
fun EditorMenuItem(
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

/** The app's icons' own size: every menu item's text starts in line. */
val EditorMenuIconSize = 32.dp

private const val HalfTurn = 180f

private val MenuWidth = 288.dp
