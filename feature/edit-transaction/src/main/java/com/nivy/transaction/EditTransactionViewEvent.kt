package com.nivy.transaction

import androidx.compose.runtime.Immutable
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CreditCard
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.wallet.data.EditTransactionDisplayLoan
import com.nivy.wallet.domain.data.CustomExchangeRateState
import com.nivy.wallet.domain.logic.TitleSuggestion
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.domain.logic.model.CreateCategoryData
import com.nivy.wallet.ui.edit.core.AccountChoice
import com.nivy.wallet.ui.edit.core.CardCharge
import kotlinx.collections.immutable.ImmutableList
import java.time.Instant
import java.time.LocalDateTime

@Immutable
data class EditTransactionViewState(
    val transactionType: TransactionType,
    val initialTitle: String?,
    // Titles used before, each with the category it's in most.
    val titleSuggestions: ImmutableList<TitleSuggestion>,
    val currency: String,
    val description: String?,
    val dateTime: Instant?,
    val dueDate: Instant?,
    // The accounts to choose from, each with what it holds and the credit cards it can be paid with.
    val accountChoices: ImmutableList<AccountChoice>,
    val account: Account?,
    val toAccount: Account?,
    // The card it's paid with; null when it's paid from the account.
    val creditCard: CreditCard?,
    // When the credit card charges this expense or transfer; null when it isn't paid with one.
    val charge: CardCharge?,
    val categories: ImmutableList<Category>,
    // The categories this type of transaction was put in most over the last 12 months.
    val mostUsedCategories: ImmutableList<Category>,
    val category: Category?,
    val amount: Double,
    // Add and Save are enabled: without an amount there's nothing to save.
    val canSave: Boolean,
    // A planned payment was changed since it was opened: its button is Save, and Pay again once saved.
    val hasChanges: Boolean,
    val displayLoanHelper: EditTransactionDisplayLoan,
    // Saved and paid, in no plan and no loan: a planned payment can repeat it, a quick add add it again.
    val repeatable: Boolean,
    val backgroundProcessingStarted: Boolean,
    val customExchangeRateState: CustomExchangeRateState,
    // The tags the tag dialog lists: those its search leaves.
    val tags: ImmutableList<Tag>,
    val transactionAssociatedTags: ImmutableList<TagId>,
    // The transaction's tags by name, whatever that search leaves.
    val tagNames: ImmutableList<String>,
    // Left out of the statistics: still counted in the balance.
    val leftOut: Boolean,
    // This opening's transaction is read and shown whole: before, the editor shows what's left of the
    // last one, filling in as this one is read.
    val loaded: Boolean,
)

sealed interface EditTransactionViewEvent {
    data class OnAmountChanged(val newAmount: Double) : EditTransactionViewEvent
    data class OnTitleChanged(val newTitle: String?) : EditTransactionViewEvent
    data class OnDescriptionChanged(val newDescription: String?) : EditTransactionViewEvent
    data class OnCategoryChanged(val newCategory: Category?) : EditTransactionViewEvent
    data class OnPayWithChanged(val account: Account, val creditCard: CreditCard?) : EditTransactionViewEvent
    data class OnToAccountChanged(val newAccount: Account) : EditTransactionViewEvent
    data class OnDueDateChanged(val newDueDate: LocalDateTime) : EditTransactionViewEvent
    data object OnChangeDate : EditTransactionViewEvent
    data object OnChangeTime : EditTransactionViewEvent
    data class OnMoveCharge(val months: Int) : EditTransactionViewEvent
    data class OnSetTransactionType(val newTransactionType: TransactionType) :
        EditTransactionViewEvent

    data object OnPayPlannedPayment : EditTransactionViewEvent
    data object Delete : EditTransactionViewEvent
    data object Duplicate : EditTransactionViewEvent
    data class CreateCategory(val data: CreateCategoryData) : EditTransactionViewEvent
    data class EditCategory(val updatedCategory: Category) : EditTransactionViewEvent
    data class CreateAccount(val data: CreateAccountData) : EditTransactionViewEvent
    data class Save(val closeScreen: Boolean) : EditTransactionViewEvent
    data class UpdateExchangeRate(val exRate: Double?) : EditTransactionViewEvent
    data class OnLeftOutChanged(val leftOut: Boolean) : EditTransactionViewEvent

    sealed interface TagEvent : EditTransactionViewEvent {
        data class SaveTag(val name: String) : TagEvent
        data class OnTagSelect(val selectedTag: Tag) : TagEvent
        data class OnTagDeSelect(val selectedTag: Tag) : TagEvent
        data class OnTagDelete(val selectedTag: Tag) : TagEvent
        data class OnTagSearch(val query: String) : TagEvent
        data class OnTagEdit(val tag: Tag) : TagEvent
    }
}
