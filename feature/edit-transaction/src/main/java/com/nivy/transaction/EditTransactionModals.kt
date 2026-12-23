package com.nivy.transaction

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.nivy.navigation.EditTransactionScreen
import com.nivy.transaction.EditTransactionViewEvent.TagEvent
import com.nivy.ui.R
import com.nivy.wallet.ui.component.tags.ShowTagModal
import com.nivy.wallet.ui.edit.core.AccountSheets
import com.nivy.wallet.ui.edit.core.CategoryDialogs
import com.nivy.wallet.ui.edit.core.OpenDialogs
import com.nivy.wallet.ui.theme.components.ChangeTransactionTypeModal
import com.nivy.wallet.ui.theme.modal.DeleteModal
import com.nivy.wallet.ui.theme.modal.ProgressModal
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import com.nivy.wallet.ui.theme.modal.edit.DescriptionModal
import com.nivy.wallet.ui.theme.modal.edit.RateHeader
import java.util.UUID

private const val ExchangeRateDecimals = 12

/** Which of the editor's modals is open, and what the open one was opened with. */
@Stable
internal class OpenModals : OpenDialogs() {
    var description by mutableStateOf(false)

    /** The account, and its card, a loan's transaction moves to once that's confirmed: its currency differs. */
    var loanAccount by mutableStateOf<EditTransactionViewEvent.OnPayWithChanged?>(null)
    var exchangeRate by mutableStateOf(false)
    var tags by mutableStateOf(false)
}

/** The editor's modals, each shown while [open] says so; [afterCategoryChoice] runs once one is chosen. */
@Composable
internal fun BoxWithConstraintsScope.EditTransactionModals(
    open: OpenModals,
    screen: EditTransactionScreen,
    state: EditTransactionViewState,
    onEvent: (EditTransactionViewEvent) -> Unit,
    afterCategoryChoice: () -> Unit,
) {
    AccountSheets(
        open = open,
        type = state.transactionType,
        accounts = state.accountChoices,
        account = state.account,
        creditCard = state.creditCard,
        toAccount = state.toAccount,
        onPayWith = { account, card ->
            val choice = EditTransactionViewEvent.OnPayWithChanged(account, card)
            if (state.displayLoanHelper.isLoan && state.account?.asset != account.asset) {
                open.loanAccount = choice
            } else {
                onEvent(choice)
            }
        },
        onToAccount = { onEvent(EditTransactionViewEvent.OnToAccountChanged(it)) },
        onCreateAccount = { onEvent(EditTransactionViewEvent.CreateAccount(it)) },
        charge = state.charge,
        onMoveCharge = { onEvent(EditTransactionViewEvent.OnMoveCharge(it)) },
    )

    CategoryDialogs(
        open = open,
        category = state.category,
        categories = state.categories,
        mostUsed = state.mostUsedCategories,
        onChoose = { onEvent(EditTransactionViewEvent.OnCategoryChanged(it)) },
        onCreate = { onEvent(EditTransactionViewEvent.CreateCategory(it)) },
        onEdit = { onEvent(EditTransactionViewEvent.EditCategory(it)) },
        afterChoice = afterCategoryChoice,
    )

    DescriptionModal(
        visible = open.description,
        description = state.description,
        onDescriptionChanged = { onEvent(EditTransactionViewEvent.OnDescriptionChanged(it)) },
        dismiss = {
            open.description = false
        }
    )

    DeleteModal(
        visible = open.delete,
        title = stringResource(R.string.confirm_deletion),
        description = stringResource(R.string.transaction_confirm_deletion_description),
        dismiss = { open.delete = false }
    ) {
        onEvent(EditTransactionViewEvent.Delete)
    }

    ChangeTransactionTypeModal(
        visible = open.changeType,
        includeTransferType = true,
        initialType = state.transactionType,
        dismiss = {
            open.changeType = false
        }
    ) {
        onEvent(EditTransactionViewEvent.OnSetTransactionType(it))
    }

    DeleteModal(
        visible = open.loanAccount != null,
        title = stringResource(R.string.confirm_account_change),
        description = stringResource(R.string.confirm_account_change_description),
        buttonText = stringResource(R.string.confirm),
        iconStart = R.drawable.ic_agreed,
        dismiss = {
            open.loanAccount = null
        }
    ) {
        open.loanAccount?.let(onEvent)
        open.loanAccount = null
    }

    ProgressModal(
        title = stringResource(R.string.confirm_account_change),
        description = stringResource(R.string.confirm_account_loan_change),
        visible = state.backgroundProcessingStarted
    )

    AmountModal(
        id = remember(screen.initialTransactionId, state.customExchangeRateState.exchangeRate) {
            UUID.randomUUID()
        },
        visible = open.exchangeRate,
        title = stringResource(R.string.exchange_rate),
        currency = "",
        unit = state.customExchangeRateState.toCurrencyCode.orEmpty(),
        header = {
            RateHeader(
                currency = state.currency,
                onReset = {
                    onEvent(EditTransactionViewEvent.UpdateExchangeRate(null))
                    open.exchangeRate = false
                },
            )
        },
        initialAmount = state.customExchangeRateState.exchangeRate,
        dismiss = { open.exchangeRate = false },
        // A rate needs more decimals than an amount (1.0853, 0.0067), as on the exchange-rates screen.
        decimalCountMax = ExchangeRateDecimals,
        onAmountChanged = {
            onEvent(EditTransactionViewEvent.UpdateExchangeRate(it))
        }
    )

    ShowTagModal(
        visible = open.tags,
        onDismiss = { open.tags = false },
        allTagList = state.tags,
        selectedTagList = state.transactionAssociatedTags,
        onTagAdd = { onEvent(TagEvent.SaveTag(name = it)) },
        onTagEdit = { onEvent(TagEvent.OnTagEdit(it)) },
        onTagDelete = { onEvent(TagEvent.OnTagDelete(it)) },
        onTagSelected = { onEvent(TagEvent.OnTagSelect(it)) },
        onTagDeSelected = { onEvent(TagEvent.OnTagDeSelect(it)) },
        onTagSearch = { onEvent(TagEvent.OnTagSearch(it)) }
    )
}
