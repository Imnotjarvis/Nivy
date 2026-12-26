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
 * it has one; delete, once the item is saved. None of them is cut or touches another: on a narrow phone
 * they stand closer, and where that leaves no room for the type, as in large text, it goes under them.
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
            { CloseButton { nav.backOrMain() } },
            { Type(type = type, onChange = onChangeTransactionTypeModal.takeIf { typeEditable }) },
            {
                menu?.invoke()
                if (initialTransactionId != null) DeleteButton(onClick = onDeleteTrnModal)
            },
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(start = PageMargin),
    ) { (closes, types, ends), constraints ->
        val width = constraints.maxWidth
        val close = closes.single().measure(Constraints())
        val named = types.single().measure(Constraints(maxWidth = width - PageMargin.roundToPx()))
        val atEnd = ends.map { it.measure(Constraints()) }

        fun roomAround(buttons: List<Placeable>) = width - close.width - buttons.sumOf { it.width }

        val all = listOf(named) + atEnd
        val onRow = roomAround(all) >= ButtonsClosest.roundToPx() * (all.size + 1)
        val after = if (onRow) all else atEnd
        // Short of room they share what there is, as much between each two as at the screen's edge.
        val room = roomAround(after)
        val apart = minOf(ButtonsApart.roundToPx(), room / (after.size + 1))
        val edge = minOf(PageMargin.roundToPx(), room - apart * after.size)

        val row = (after + close).maxOf { it.height }
        val under = row + UnderRowGap.roundToPx()
        layout(width, if (onRow) row else under + named.height) {
            fun Placeable.placeOnRow(x: Int) = placeRelative(x, Alignment.CenterVertically.align(height, row))

            close.placeOnRow(0)
            after.foldRight(width - edge) { button, end ->
                button.placeOnRow(end - button.width)
                end - button.width - apart
            }
            if (!onRow) named.placeRelative(0, under)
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

// The buttons' room from the screen's edges and from each other, the least of it before the type goes under
// the others, and the type's from those then.
private val PageMargin = 24.dp
private val ButtonsApart = 12.dp
private val ButtonsClosest = 8.dp
private val UnderRowGap = 8.dp
