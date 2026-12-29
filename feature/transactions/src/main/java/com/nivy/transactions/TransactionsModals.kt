package com.nivy.transactions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.navigation.TransactionsScreen
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData
import com.nivy.wallet.ui.theme.modal.DeleteConfirmationModal
import com.nivy.wallet.ui.theme.modal.DeleteModal
import com.nivy.wallet.ui.theme.wallet.PeriodSelector
import com.nivy.wallet.ui.theme.wallet.backToThisMonth

internal fun LazyListScope.choosePeriodModal(
    period: TimePeriod,
    initWithTransactions: Boolean,
    itemColor: Color,
    onEvent: (TransactionsEvent) -> Unit,
) {
    item {
        Box {
            RoundedTopJoin(itemColor)

            PeriodSelector(
                modifier = Modifier.padding(top = 16.dp),
                period = period,
                onPreviousMonth = { if (!initWithTransactions) onEvent(TransactionsEvent.PreviousMonth) },
                onNextMonth = { if (!initWithTransactions) onEvent(TransactionsEvent.NextMonth) },
                onShowChoosePeriodModal = {
                    if (!initWithTransactions) {
                        onEvent(TransactionsEvent.OnChoosePeriodModalData(ChoosePeriodModalData(period = period)))
                    }
                },
                onThisMonth = if (initWithTransactions) {
                    null
                } else {
                    backToThisMonth(period) { onEvent(TransactionsEvent.SetPeriod(it)) }
                },
            )
        }
    }
}

@Composable
internal fun BoxWithConstraintsScope.DeleteModals(
    screen: TransactionsScreen,
    state: TransactionsState,
    onEvent: (TransactionsEvent) -> Unit,
) {
    val account = state.account
    val overdue = state.overdue
    var typeTheNameVisible by remember { mutableStateOf(false) }

    DeleteModal(
        visible = state.deleteModalVisible,
        title = stringResource(R.string.delete_question, (account?.name ?: state.category?.name)?.value.orEmpty()),
        description = listOf(
            if (account != null) {
                stringResource(R.string.account_confirm_deletion_description)
            } else {
                stringResource(R.string.category_confirm_deletion_description)
            }
        ).plus(state.budgetsDeletedToo.map { stringResource(R.string.budget_deleted_too, it) }).joinToString("\n\n"),
        buttonText = stringResource(R.string.continue_label),
        iconStart = null,
        dismiss = { onEvent(TransactionsEvent.OnDeleteModalVisible(false)) },
    ) {
        typeTheNameVisible = true
    }

    DeleteConfirmationModal(
        visible = typeTheNameVisible,
        title = stringResource(id = R.string.confirm_deletion),
        description = if (account != null) {
            stringResource(
                id = R.string.account_confirm_deletion_type_account_name,
                account.name.value
            )
        } else {
            stringResource(R.string.please_type_category_name, state.category?.name?.value ?: "")
        },
        hint = stringResource(if (account != null) R.string.account_name else R.string.category_name),
        onAccountNameChange = { onEvent(TransactionsEvent.UpdateAccountDeletionState(it)) },
        enableDeletionButton = state.enableDeletionButton,
        dismiss = {
            onEvent(TransactionsEvent.UpdateAccountDeletionState(""))
            typeTheNameVisible = false
            onEvent(TransactionsEvent.OnDeleteModalVisible(false))
        }
    ) {
        onEvent(TransactionsEvent.Delete(screen))
        onEvent(TransactionsEvent.UpdateAccountDeletionState(""))
        onEvent(TransactionsEvent.OnDeleteModalVisible(false))
    }

    DeleteModal(
        visible = state.skipAllModalVisible,
        title = stringResource(R.string.confirm_skip_all),
        description = stringResource(R.string.confirm_skip_all_description),
        buttonText = stringResource(R.string.skip_all),
        iconStart = R.drawable.ic_agreed,
        dismiss = { onEvent(TransactionsEvent.SetSkipAllModalVisible(false)) },
    ) {
        onEvent(TransactionsEvent.SkipTransactions(overdue))
        onEvent(TransactionsEvent.SetSkipAllModalVisible(false))
    }
}
