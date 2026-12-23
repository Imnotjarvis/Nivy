package com.nivy.quickadd.edit

import androidx.compose.runtime.Immutable
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CreditCard
import com.nivy.navigation.EditQuickAddScreen
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.domain.logic.model.CreateCategoryData
import com.nivy.wallet.ui.edit.core.AccountChoice
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class EditQuickAddState(
    val type: TransactionType,
    // 0 when it's entered each time.
    val amount: Double,
    val initialTitle: String?,
    val currency: String = "",
    // The accounts to choose from, each with what it holds and the credit cards it can be paid with.
    val accountChoices: ImmutableList<AccountChoice> = persistentListOf(),
    val account: Account? = null,
    // The account a transfer goes to; null for an income or an expense.
    val toAccount: Account? = null,
    // The card it's paid with; null when it's paid from the account.
    val creditCard: CreditCard? = null,
    val categories: ImmutableList<Category> = persistentListOf(),
    // The categories this type of transaction was put in most over the last 12 months.
    val mostUsedCategories: ImmutableList<Category> = persistentListOf(),
    val category: Category? = null,
    // Whether the form makes a quick add: an account, and for a transfer another one to go to.
    val canSave: Boolean = false,
    // This opening's quick add is read and shown whole: before, this can still be the last one's.
    val loaded: Boolean = false,
)

/** What the editor shows until its quick add is read: what it was opened with, and nothing of the last one. */
internal fun EditQuickAddScreen.unread() = EditQuickAddState(
    type = type,
    amount = amount ?: 0.0,
    initialTitle = title,
)

sealed interface EditQuickAddEvent {
    data class OnTypeChanged(val type: TransactionType) : EditQuickAddEvent
    data class OnTitleChanged(val title: String?) : EditQuickAddEvent
    data class OnAmountChanged(val amount: Double) : EditQuickAddEvent
    data class OnPayWithChanged(val account: Account, val creditCard: CreditCard?) : EditQuickAddEvent
    data class OnToAccountChanged(val account: Account) : EditQuickAddEvent
    data class OnCategoryChanged(val category: Category?) : EditQuickAddEvent
    data class OnCreateCategory(val data: CreateCategoryData) : EditQuickAddEvent
    data class OnEditCategory(val category: Category) : EditQuickAddEvent
    data class OnCreateAccount(val data: CreateAccountData) : EditQuickAddEvent
    data object OnSave : EditQuickAddEvent
    data object OnDelete : EditQuickAddEvent
}
