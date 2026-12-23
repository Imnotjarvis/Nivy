package com.nivy.planned.edit

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.nivy.ui.R
import com.nivy.wallet.ui.edit.core.AccountSheets
import com.nivy.wallet.ui.edit.core.CategoryDialogs
import com.nivy.wallet.ui.edit.core.NewItemStep
import com.nivy.wallet.ui.edit.core.OpenDialogs
import com.nivy.wallet.ui.theme.components.ChangeTransactionTypeModal
import com.nivy.wallet.ui.theme.modal.DeleteModal
import com.nivy.wallet.ui.theme.modal.RecurringRuleModal
import com.nivy.wallet.ui.theme.modal.RecurringRuleModalData
import com.nivy.wallet.ui.theme.modal.edit.DescriptionModal

/** Which of the editor's modals is open, and what the open one was opened with. */
@Stable
internal class OpenModals : OpenDialogs() {
    var description by mutableStateOf(false)
    var schedule by mutableStateOf<RecurringRuleModalData?>(null)
}

/** The schedule dialog's start: the plan's schedule as it is. */
internal fun EditPlannedScreenState.scheduleModalData() = RecurringRuleModalData(
    initialStartDate = startDate,
    initialIntervalN = intervalN,
    initialIntervalType = intervalType,
    initialOneTime = oneTime,
    initialEndDate = endDate,
)

/**
 * The editor's modals, each shown while [open] says so. [afterStep] runs once one that a new plan asks for
 * has its answer, for what comes next.
 */
@Composable
internal fun BoxWithConstraintsScope.EditPlannedModals(
    open: OpenModals,
    state: EditPlannedScreenState,
    onEvent: (EditPlannedScreenEvent) -> Unit,
    afterStep: (NewItemStep) -> Unit,
) {
    AccountSheets(
        open = open,
        type = state.transactionType,
        accounts = state.accountChoices,
        account = state.account,
        creditCard = state.creditCard,
        toAccount = state.toAccount,
        onPayWith = { account, card -> onEvent(EditPlannedScreenEvent.OnPayWithChanged(account, card)) },
        onToAccount = { onEvent(EditPlannedScreenEvent.OnToAccountChanged(it)) },
        onCreateAccount = { onEvent(EditPlannedScreenEvent.OnCreateAccount(it)) },
    )

    CategoryDialogs(
        open = open,
        category = state.category,
        categories = state.categories,
        mostUsed = state.mostUsedCategories,
        onChoose = { onEvent(EditPlannedScreenEvent.OnCategoryChanged(it)) },
        onCreate = {
            onEvent(EditPlannedScreenEvent.OnCreateCategory(it))
            afterStep(NewItemStep.Category)
        },
        onEdit = { onEvent(EditPlannedScreenEvent.OnEditCategory(it)) },
        afterChoice = { afterStep(NewItemStep.Category) },
    )

    DescriptionModal(
        visible = open.description,
        description = state.description,
        onDescriptionChanged = { onEvent(EditPlannedScreenEvent.OnDescriptionChanged(it)) },
        dismiss = { open.description = false }
    )

    DeleteModal(
        visible = open.delete,
        title = stringResource(R.string.confirm_deletion),
        description = stringResource(R.string.planned_payment_confirm_deletion_description),
        dismiss = { open.delete = false }
    ) {
        open.delete = false
        onEvent(EditPlannedScreenEvent.OnDelete)
    }

    ChangeTransactionTypeModal(
        title = stringResource(R.string.set_payment_type),
        visible = open.changeType,
        includeTransferType = true,
        initialType = state.transactionType,
        dismiss = {
            open.changeType = false
            // Closed without a choice too: the plan keeps the type it opened with.
            afterStep(NewItemStep.Type)
        }
    ) {
        onEvent(EditPlannedScreenEvent.OnSetTransactionType(it))
    }

    RecurringRuleModal(
        modal = open.schedule,
        onRuleChanged = {
            onEvent(EditPlannedScreenEvent.OnRuleChanged(it))
            afterStep(NewItemStep.Schedule)
        },
        dismiss = { open.schedule = null }
    )
}
