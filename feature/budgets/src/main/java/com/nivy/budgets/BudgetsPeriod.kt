package com.nivy.budgets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.base.time.TimeProvider
import com.nivy.wallet.data.model.TimePeriod
import dagger.hilt.android.scopes.ActivityRetainedScoped
import javax.inject.Inject

/**
 * The period Budgets shows, on its tab and on a budget's page alike: one picked on either is the
 * other's too. It's Budgets' own, apart from the one Home shares with the other screens, and lives as
 * long as the two's view models: opened anew, Budgets starts on this month.
 */
@ActivityRetainedScoped
class BudgetsPeriod @Inject constructor(private val timeProvider: TimeProvider) {
    /** Null until the tab first loads, on this month. */
    var selected: TimePeriod? by mutableStateOf(null)
        private set

    fun select(period: TimePeriod) {
        selected = period
    }

    /**
     * Selects the month [increment] months from the one selected, and says whether it did: a range, the
     * last N or all time has no month before or after it.
     */
    fun step(increment: Long): Boolean {
        val period = selected
        val month = period?.month ?: return false
        select(month.incrementMonthPeriod(increment, period.year ?: timeProvider.localDateNow().year))
        return true
    }
}
