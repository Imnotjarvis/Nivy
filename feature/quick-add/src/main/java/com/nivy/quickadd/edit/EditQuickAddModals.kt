package com.nivy.quickadd.edit

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nivy.ui.R
import com.nivy.wallet.ui.edit.core.AccountSheets
import com.nivy.wallet.ui.edit.core.CategoryDialogs
import com.nivy.wallet.ui.edit.core.NewItemStep
import com.nivy.wallet.ui.edit.core.OpenDialogs
import com.nivy.wallet.ui.theme.components.ChangeTransactionTypeModal
import com.nivy.wallet.ui.theme.modal.DeleteModal

/**
 * The editor's modals, each shown while [open] says so. [afterStep] runs once one that a new quick add asks
 * for has its answer, for what comes next.
 */
@Composable
internal fun BoxWithConstraintsScope.EditQuickAddModals(
    open: OpenDialogs,
    state: EditQuickAddState,
    onEvent: (EditQuickAddEvent) -> Unit,
    afterStep: (NewItemStep) -> Unit,
) {
    AccountSheets(
        open = open,
        type = state.type,
        accounts = state.accountChoices,
        account = state.account,
        creditCard = state.creditCard,
        toAccount = state.toAccount,
        onPayWith = { account, card -> onEvent(EditQuickAddEvent.OnPayWithChanged(account, card)) },
        onToAccount = { onEvent(EditQuickAddEvent.OnToAccountChanged(it)) },
        onCreateAccount = { onEvent(EditQuickAddEvent.OnCreateAccount(it)) },
    )

    CategoryDialogs(
        open = open,
        category = state.category,
        categories = state.categories,
        mostUsed = state.mostUsedCategories,
        onChoose = { onEvent(EditQuickAddEvent.OnCategoryChanged(it)) },
        onCreate = {
            onEvent(EditQuickAddEvent.OnCreateCategory(it))
            afterStep(NewItemStep.Category)
        },
        onEdit = { onEvent(EditQuickAddEvent.OnEditCategory(it)) },
        afterChoice = { afterStep(NewItemStep.Category) },
    )

    DeleteModal(
        visible = open.delete,
        title = stringResource(R.string.confirm_deletion),
        description = stringResource(R.string.quick_add_confirm_deletion_description),
        dismiss = { open.delete = false },
    ) {
        open.delete = false
        onEvent(EditQuickAddEvent.OnDelete)
    }

    ChangeTransactionTypeModal(
        title = stringResource(R.string.set_payment_type),
        visible = open.changeType,
        includeTransferType = true,
        initialType = state.type,
        dismiss = {
            open.changeType = false
            // Closed without a choice too: the quick add keeps the type it opened with.
            afterStep(NewItemStep.Type)
        },
    ) {
        onEvent(EditQuickAddEvent.OnTypeChanged(it))
    }
}
