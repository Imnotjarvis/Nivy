package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.ui.R
import com.nivy.design.system.colors.Green
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.ModalDone
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.dialogOpening
import androidx.compose.material3.MaterialTheme

@Suppress("ParameterNaming")
@Composable
fun BoxWithConstraintsScope.ChangeTransactionTypeModal(
    visible: Boolean,
    includeTransferType: Boolean,
    initialType: TransactionType,
    dismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = stringResource(R.string.set_transaction_type),
    onTransactionTypeChanged: (TransactionType) -> Unit
) {
    var transactionType by remember(dialogOpening(visible)) {
        mutableStateOf(initialType)
    }

    fun pick(type: TransactionType) {
        transactionType = type
        onTransactionTypeChanged(type)
        dismiss()
    }

    NivyModal(
        modifier = modifier,
        visible = visible,
        dismiss = dismiss,
        primaryAction = {
            ModalDone { pick(transactionType) }
        }
    ) {
        @Composable
        fun Option(
            type: TransactionType,
            @StringRes name: Int,
            @DrawableRes icon: Int,
            fill: Color,
            content: Color = White
        ) = SelectableOptionRow(
            modifier = Modifier.testTag("modal_type_${type.name}"),
            text = stringResource(name),
            icon = icon,
            selected = transactionType == type,
            selectedFill = fill,
            selectedContent = content,
        ) { pick(type) }

        Spacer(Modifier.height(32.dp))

        ModalTitle(text = title)

        Spacer(Modifier.height(32.dp))

        Option(TransactionType.INCOME, R.string.income, R.drawable.ic_income, fill = Green)

        Spacer(Modifier.height(12.dp))

        Option(
            TransactionType.EXPENSE,
            R.string.expense,
            R.drawable.ic_expense,
            fill = MaterialTheme.colorScheme.onSurface,
            content = MaterialTheme.colorScheme.surface,
        )

        if (includeTransferType) {
            Spacer(Modifier.height(12.dp))

            Option(TransactionType.TRANSFER, R.string.transfer, R.drawable.ic_transfer, fill = Nivy)
        }

        Spacer(Modifier.height(48.dp))
    }
}
