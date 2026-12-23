package com.nivy.budgets.page

import androidx.compose.runtime.Immutable
import com.nivy.budgets.BudgetModalData
import com.nivy.budgets.range.BudgetRange
import com.nivy.data.model.Account
import com.nivy.data.model.Budget
import com.nivy.data.model.Category
import com.nivy.data.model.Expense
import com.nivy.navigation.BudgetPageScreen
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.ui.component.Breakdown
import kotlinx.collections.immutable.ImmutableList
import java.util.UUID

@Immutable
data class BudgetPageState(
    /** The page as it was opened, which the budget and its content are of: null until one is. */
    val screen: BudgetPageScreen? = null,
    /** The budget as it was last read, or, until then, as the page was opened with it. */
    val budget: Budget? = null,
    /** The period Budgets shows, the tab's as much as the page's. */
    val period: TimePeriod,
    /** What the budget spent in the [period]: null while it's on its way. */
    val content: BudgetPageContent? = null,
    /** What the split was last chosen to be by, for a budget whose expenses are of several accounts. */
    val breakdown: Breakdown = Breakdown.Categories,
    val compactTransactions: Boolean = false,
    val showAccountColors: Boolean = false,
    val budgetModalData: BudgetModalData? = null,
) {
    /**
     * This state for the page opened as [opened]. Every budget's page has the same view model, which
     * holds what the last one left until this one starts: it's this one's too when it's the same page,
     * uncovered, and what it spent when it's the same budget opened again. Of any other, nothing is shown
     * but the budget itself.
     */
    fun on(opened: BudgetPageScreen): BudgetPageState = when {
        screen === opened -> this
        budget == opened.budget -> copy(budgetModalData = null)
        else -> copy(budget = opened.budget, content = null, budgetModalData = null)
    }
}

/** What a budget spent in a [period], in the base currency: all of its page but the budget's name. */
@Immutable
data class BudgetPageContent(
    val period: TimePeriod,
    /** The period's dates, with both ends. */
    val range: ClosedTimeRange,
    val spent: Double,
    /** What the budget allows over the period. */
    val limit: Double,
    /** What it spent that's left out of the statistics, and so of [spent]. */
    val leftOut: Double,
    /**
     * The budget alone a month at a time, or a year: the months that end in the period's, when that's a
     * month; otherwise the period's own.
     */
    val parts: BudgetRange,
    /** What was [spent] by category, and by account, most first: each adds up to it. */
    val categories: ImmutableList<CategorySpent>,
    val accounts: ImmutableList<AccountSpent>,
    /** The accounts its expenses are of, which a category's page opened from this one keeps to. */
    val paidFrom: ImmutableList<UUID>,
    /** Its expenses, by day. */
    val history: ImmutableList<TransactionHistoryItem>,
    /** What the expenses' rows are drawn with, and the currency of every amount here. */
    val baseData: AppBaseData,
) {
    /** Whether it splits by account too: only where more than one paid, as one would be all of it. */
    val splitsByAccount: Boolean get() = accounts.size > 1

    /** What it splits by, with [chosen] picked: by category where that's its only split. */
    fun splitBy(chosen: Breakdown): Breakdown = if (splitsByAccount) chosen else Breakdown.Categories
}

/** What a [category] took of a budget, null for expenses without one, and all its [expenses] there. */
@Immutable
data class CategorySpent(val category: Category?, val amount: Double, val expenses: ImmutableList<Expense>)

/** What an [account] paid of a budget's expenses. */
@Immutable
data class AccountSpent(val account: Account, val amount: Double)
