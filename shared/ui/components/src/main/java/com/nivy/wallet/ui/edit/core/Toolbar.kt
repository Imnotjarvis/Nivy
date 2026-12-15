package com.nivy.wallet.ui.edit.core

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
 * it has one; delete, once the item is saved.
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
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(24.dp))

        val nav = navigation()
        CloseButton {
            nav.back()
        }

        Spacer(Modifier.weight(1f))

        val (typeName, typeIcon) = when (type) {
            TransactionType.INCOME -> R.string.income to R.drawable.ic_income
            TransactionType.EXPENSE -> R.string.expense to R.drawable.ic_expense
            TransactionType.TRANSFER -> R.string.transfer to R.drawable.ic_transfer
        }
        if (typeEditable) {
            // Every type has its button, so a transfer can become an income or an expense again.
            NivyOutlinedButton(
                text = stringResource(typeName),
                iconStart = typeIcon
            ) {
                onChangeTransactionTypeModal()
            }
        } else {
            TypeName(text = stringResource(typeName), icon = typeIcon)
        }

        Spacer(Modifier.width(12.dp))

        if (menu != null) {
            menu()

            // Before delete, or at the screen's edge when it's the last button.
            Spacer(Modifier.width(if (initialTransactionId != null) 12.dp else 24.dp))
        }

        if (initialTransactionId != null) {
            DeleteButton {
                onDeleteTrnModal()
            }

            Spacer(Modifier.width(24.dp))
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
