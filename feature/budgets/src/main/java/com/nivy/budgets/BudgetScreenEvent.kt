package com.nivy.budgets

import com.nivy.budgets.model.DisplayBudget
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.CategoryId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble

sealed interface BudgetScreenEvent {
    /** The Budget tab shows: it loads again, on the month it showed. */
    data object OnOpen : BudgetScreenEvent

    /** The bar's + on the Budget tab: the dialog of a new budget. */
    data object OnNewBudget : BudgetScreenEvent
    data class OnReorder(val newOrder: List<DisplayBudget>) : BudgetScreenEvent
    data class OnCreateBudget(
        val name: NotBlankTrimmedString,
        val amount: PositiveDouble,
        val categories: List<CategoryId>,
        val accounts: List<AccountId>,
    ) : BudgetScreenEvent
    data class OnEditBudget(val budget: Budget) : BudgetScreenEvent
    data class OnDeleteBudget(val budget: Budget) : BudgetScreenEvent
    data class OnReorderModalVisible(val visible: Boolean) : BudgetScreenEvent
    data class OnBudgetModalData(val budgetModalData: BudgetModalData?) : BudgetScreenEvent
    data object OnPreviousMonth : BudgetScreenEvent
    data object OnNextMonth : BudgetScreenEvent
    data object OnThisMonth : BudgetScreenEvent

    /**
     * The buckets saved: the fixed [salary], and what's [setAside] of it as an amount; set as a
     * [share] of the salary, from 0 to 1, the amount stored is that part of the salary.
     */
    data class OnSaveBuckets(val salary: Double, val setAside: Double, val share: Double?) : BudgetScreenEvent
}
