package com.nivy.planned.edit

import androidx.compose.runtime.Immutable
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CreditCard
import com.nivy.navigation.EditPlannedScreen
import com.nivy.wallet.ui.edit.core.AccountChoice
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.LocalDateTime

@Immutable
data class EditPlannedScreenState(
    val transactionType: TransactionType,
    val amount: Double,
    val initialTitle: String?,
    val description: String?,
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
    val startDate: LocalDateTime? = null,
    val intervalN: Int? = null,
    val intervalType: IntervalType? = null,
    val oneTime: Boolean = false,
    // The last day a repeating plan can fall on; null when it doesn't end.
    val endDate: LocalDateTime? = null,
    // Added on its due date when the app opens, without a Pay or Get tap.
    val automatic: Boolean = false,
    // Whether the form makes a rule: a start date, an interval or one time, and an amount.
    val canSave: Boolean = false,
    // This opening's plan is read and shown whole: before, this can still be the last one's.
    val loaded: Boolean = false,
)

/** What the editor shows until its plan is read: what it was opened with, and nothing of the last one. */
internal fun EditPlannedScreen.unread() = EditPlannedScreenState(
    transactionType = type,
    amount = amount ?: 0.0,
    initialTitle = title,
    description = description,
)
