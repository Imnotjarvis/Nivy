package com.nivy.transactions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.navigation.TransactionsScreen
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.modal.DeleteConfirmationModal
import com.nivy.wallet.ui.theme.modal.DeleteModal
import com.nivy.wallet.ui.theme.modal.retainState
import com.nivy.wallet.ui.theme.wallet.PeriodSelector
import com.nivy.wallet.ui.theme.wallet.backToThisMonth

internal fun LazyListScope.choosePeriodModal(
    period: TimePeriod,
    initWithTransactions: Boolean,
    itemColor: Color,
    onChoose: () -> Unit,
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
                onShowChoosePeriodModal = { if (!initWithTransactions) onChoose() },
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
    val account = state.content.account
    val name = (account?.name ?: state.content.category?.name)?.value
    var typeTheNameVisible by retainState { false }
    var typedName by retainState { "" }

    DeleteModal(
        visible = state.deleteModalVisible,
        title = stringResource(R.string.delete_question, name.orEmpty()),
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
            stringResource(R.string.account_confirm_deletion_type_account_name, name.orEmpty())
        } else {
            stringResource(R.string.please_type_category_name, name.orEmpty())
        },
        hint = stringResource(if (account != null) R.string.account_name else R.string.category_name),
        onAccountNameChange = { typedName = it },
        enableDeletionButton = typedName == name,
        dismiss = {
            typedName = ""
            typeTheNameVisible = false
            onEvent(TransactionsEvent.OnDeleteModalVisible(false))
        }
    ) {
        onEvent(TransactionsEvent.Delete(screen))
        // Another tap meanwhile does nothing.
        typedName = ""
        onEvent(TransactionsEvent.OnDeleteModalVisible(false))
    }
}
