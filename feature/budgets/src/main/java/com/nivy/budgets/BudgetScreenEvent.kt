package com.nivy.budgets

import com.nivy.budgets.model.DisplayBudget
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.CategoryId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.wallet.data.model.TimePeriod
import java.time.YearMonth

sealed interface BudgetScreenEvent {
    /** The Budget tab shows: it loads again, on the period picked, or this month. */
    data object OnOpen : BudgetScreenEvent

    /** The + in the Budget tab's header: the dialog of a new budget. */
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

    /** A period picked in the period's dialog: a month, or any other, a range, the last N, all time. */
    data class OnSetPeriod(val period: TimePeriod) : BudgetScreenEvent

    /**
     * The buckets saved: the fixed [salary], and what's [setAside] of it as an amount; set as a
     * [share] of the salary, from 0 to 1, the amount stored is that part of the salary. [fromIncome]:
     * each month's salary is what comes in that month, the fixed one kept for when it's set again.
     * [carrySince]: the month from which what a month doesn't spend carries over; none, it's off.
     */
    data class OnSaveBuckets(
        val salary: Double,
        val setAside: Double,
        val share: Double?,
        val fromIncome: Boolean = false,
        val carrySince: YearMonth? = null,
    ) : BudgetScreenEvent
}
