package com.nivy.wallet.ui.edit.core

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.CloseButton
import com.nivy.wallet.ui.theme.components.DeleteButton
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import java.util.UUID

/**
 * An editor's top row: close; the type, a button to change it, or only its name where it can't
 * change ([typeEditable] false, as a loan record's); [menu], a button of the editor's own, when
 * it has one; delete, once the item is saved. None of them is cut: where there's no room for the type
 * between the others, as in large text on a narrow phone, it goes under them.
 */
@Composable
fun Toolbar(
    type: TransactionType,
    initialTransactionId: UUID?,

    onDeleteTrnModal: () -> Unit,
    onChangeTransactionTypeModal: () -> Unit,

    modifier: Modifier = Modifier,
    typeEditable: Boolean = true,
    menu: (@Composable () -> Unit)? = null,
) {
    val nav = navigation()
    Layout(
        contents = listOf(
            { CloseButton { nav.back() } },
            { Type(type = type, onChange = onChangeTransactionTypeModal.takeIf { typeEditable }) },
            {
                EndButtons(menu = menu, onDelete = onDeleteTrnModal.takeIf { initialTransactionId != null })
            },
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(start = PageMargin),
    ) { (closes, types, ends), constraints ->
        val width = constraints.maxWidth
        val close = closes.single().measure(Constraints())
        val end = ends.single().measure(Constraints())
        val named = types.single().measure(Constraints(maxWidth = width - PageMargin.roundToPx()))

        // The room after the last button gives way before any of them does.
        val between = maxOf(close.width, width - end.width - named.width)
        val onRow = between + named.width + end.width - PageMargin.roundToPx() <= width
        val row = maxOf(close.height, end.height, if (onRow) named.height else 0)
        val under = row + UnderRowGap.roundToPx()
        layout(width, if (onRow) row else under + named.height) {
            fun Placeable.placeOnRow(x: Int) = placeRelative(x, Alignment.CenterVertically.align(height, row))

            close.placeOnRow(0)
            if (onRow) named.placeOnRow(between) else named.placeRelative(0, under)
            end.placeOnRow(if (onRow) between + named.width else width - end.width)
        }
    }
}

// Every type has its button, so a transfer can become an income or an expense again.
@Composable
private fun Type(type: TransactionType, onChange: (() -> Unit)?) {
    val (name, icon) = when (type) {
        TransactionType.INCOME -> R.string.income to R.drawable.ic_income
        TransactionType.EXPENSE -> R.string.expense to R.drawable.ic_expense
        TransactionType.TRANSFER -> R.string.transfer to R.drawable.ic_transfer
    }
    if (onChange != null) {
        NivyOutlinedButton(text = stringResource(name), iconStart = icon, onClick = onChange)
    } else {
        TypeName(text = stringResource(name), icon = icon)
    }
}

// What's after the type, with the room around it.
@Composable
private fun EndButtons(menu: (@Composable () -> Unit)?, onDelete: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(12.dp))

        if (menu != null) {
            menu()

            // Before delete, or at the screen's edge when it's the last button.
            Spacer(Modifier.width(if (onDelete != null) 12.dp else PageMargin))
        }

        if (onDelete != null) {
            DeleteButton(onClick = onDelete)

            Spacer(Modifier.width(PageMargin))
        }
    }
}

// The type where it can't change: its name, without the outline that offers a tap.
@Composable
private fun TypeName(text: String, @DrawableRes icon: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        NivyIcon(icon = icon, tint = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(4.dp))
        Text(
            modifier = Modifier.padding(vertical = 12.dp),
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            ),
        )
    }
}

// The buttons' room from the screen's edges, and the type's from the buttons it goes under.
private val PageMargin = 24.dp
private val UnderRowGap = 8.dp
