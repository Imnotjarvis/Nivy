package com.nivy.wallet.ui.edit.core

import androidx.compose.runtime.Immutable
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CreditCard
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.domain.logic.model.CreateCategoryData
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** What a planned payment's and a quick add's editor both show of their item. */
@Immutable
data class ItemFormState(
    val type: TransactionType,
    // 0 while it has none.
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
    // Whether the form is complete, but for the account a transfer goes to.
    val canSave: Boolean = false,
    // This opening's item is read and shown whole: before, this can still be the last one's.
    val loaded: Boolean = false,
)

sealed interface ItemFormEvent {
    data class OnTypeChanged(val type: TransactionType) : ItemFormEvent
    data class OnTitleChanged(val title: String?) : ItemFormEvent
    data class OnAmountChanged(val amount: Double) : ItemFormEvent
    data class OnPayWithChanged(val account: Account, val creditCard: CreditCard?) : ItemFormEvent
    data class OnToAccountChanged(val account: Account) : ItemFormEvent
    data class OnCategoryChanged(val category: Category?) : ItemFormEvent
    data class OnCreateCategory(val data: CreateCategoryData) : ItemFormEvent
    data class OnEditCategory(val category: Category) : ItemFormEvent
    data class OnCreateAccount(val data: CreateAccountData) : ItemFormEvent
    data object OnSave : ItemFormEvent
    data object OnDelete : ItemFormEvent
}
