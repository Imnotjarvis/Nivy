package com.nivy.transactions

import com.nivy.data.model.Account
import com.nivy.data.model.AccountValue
import com.nivy.data.model.Category
import com.nivy.data.model.CreditCard
import com.nivy.data.model.Transaction
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.navigation.TransactionsScreen
import com.nivy.transactions.investment.ValueRange
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData

/** What's done on the page that's open, which the view model knows. */
sealed interface TransactionsEvent {
    data class SetUpcomingExpanded(val expanded: Boolean) : TransactionsEvent
    data class SetValuesExpanded(val expanded: Boolean) : TransactionsEvent
    data class SetPeriodChartExpanded(val expanded: Boolean) : TransactionsEvent

    /** Shows an investment's value over another [range], and leaves the page's period as it is. */
    data class SetValueRange(val range: ValueRange) : TransactionsEvent

    /** Lists every value of an investment, those after the latest few too. */
    data object ShowAllValues : TransactionsEvent
    data class SaveValue(val value: AccountValue) : TransactionsEvent
    data class DeleteValue(val value: AccountValue) : TransactionsEvent
    data class SetOverdueExpanded(val expanded: Boolean) : TransactionsEvent

    data class SetPeriod(val period: TimePeriod) : TransactionsEvent
    data object NextMonth : TransactionsEvent
    data object PreviousMonth : TransactionsEvent
    data class Delete(val screen: TransactionsScreen) : TransactionsEvent
    data class EditCategory(val updatedCategory: Category) : TransactionsEvent

    /** Opens the account's dialog, with [adjustBalance] on the number keys of its balance. */
    data class OnEditAccountClick(val adjustBalance: Boolean) : TransactionsEvent
    data object OnDismissAccountModal : TransactionsEvent
    data class EditAccount(
        val account: Account,
        // Null when it's left as it was.
        val newBalance: Double?,
        val creditCards: List<CreditCard>?,
    ) : TransactionsEvent

    data class PayOrGet(val transaction: Transaction) : TransactionsEvent
    data class SkipTransaction(val transaction: Transaction) : TransactionsEvent
    data class SkipTransactions(val transactions: List<Transaction>) : TransactionsEvent
    data class UpdateAccountDeletionState(val confirmationText: String) : TransactionsEvent
    data class SetSkipAllModalVisible(val visible: Boolean) : TransactionsEvent
    data class OnDeleteModalVisible(val delete: Boolean) : TransactionsEvent
    data class OnChoosePeriodModalData(val data: ChoosePeriodModalData?) : TransactionsEvent
}
