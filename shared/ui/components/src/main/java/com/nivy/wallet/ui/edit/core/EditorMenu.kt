package com.nivy.wallet.ui.edit.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.data.model.CreditCard
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.IconSize
import com.nivy.wallet.ui.theme.components.NivyIcon
import kotlinx.collections.immutable.ImmutableList

/** The card menu's items: "Debit" and each of the [cards], the [selected] one checked. */
@Composable
internal fun CardMenuItems(
    cards: ImmutableList<CreditCard>,
    selected: CreditCard?,
    onSelect: (CreditCard?) -> Unit,
) {
    (listOf(null) + cards).forEach { card ->
        val chosen = card?.id == selected?.id
        EditorMenuItem(
            text = card?.name?.value ?: stringResource(R.string.card_choice_debit),
            weight = if (chosen) FontWeight.ExtraBold else FontWeight.SemiBold,
            onClick = { onSelect(card) },
        ) {
            // Every item the same height, the chosen one checked.
            Box(Modifier.size(MenuIconRoom)) {
                if (chosen) NivyIcon(icon = R.drawable.ic_check, size = IconSize.Large)
            }
        }
    }
}

/** An item of an editor's menu: its [icon], one of the app's own, large, then its text. */
@Composable
fun EditorMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.SemiBold,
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
                    fontWeight = weight,
                ),
            )
        },
        leadingIcon = icon,
        onClick = onClick,
    )
}

// As much as an icon takes, so every item's text starts in line.
private val MenuIconRoom = 32.dp

private val MenuWidth = 288.dp
