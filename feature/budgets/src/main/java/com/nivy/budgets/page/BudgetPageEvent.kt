package com.nivy.budgets.page

import com.nivy.data.model.Budget
import com.nivy.navigation.BudgetPageScreen
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.Breakdown

sealed interface BudgetPageEvent {
    /**
     * The page shows, opened as [screen], or what it shows changed from outside it, as Undo does: it loads
     * again, on the period Budgets shows.
     */
    data class OnStart(val screen: BudgetPageScreen) : BudgetPageEvent
    data object OnPreviousMonth : BudgetPageEvent
    data object OnNextMonth : BudgetPageEvent

    /** A period picked: a month, or any other, a range, the last N, all time. */
    data class OnSetPeriod(val period: TimePeriod) : BudgetPageEvent
    data class OnBreakdown(val breakdown: Breakdown) : BudgetPageEvent

    /** The pencil in the page's header: the budget's dialog opens. */
    data object OnEdit : BudgetPageEvent
    data object OnDismissDialog : BudgetPageEvent
    data class OnSave(val budget: Budget) : BudgetPageEvent

    /** The budget deleted from its dialog, once the dialog's question is answered. */
    data class OnDelete(val budget: Budget) : BudgetPageEvent
}
