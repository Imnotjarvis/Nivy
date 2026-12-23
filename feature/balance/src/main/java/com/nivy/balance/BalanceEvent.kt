package com.nivy.balance

import com.nivy.wallet.data.model.TimePeriod
import java.time.LocalDate

sealed interface BalanceEvent {
    data class OnSetPeriod(val timePeriod: TimePeriod) : BalanceEvent
    data object OnPreviousMonth : BalanceEvent
    data object OnNextMonth : BalanceEvent

    /** The [point] picked on Spent each day's chart, by its first day. */
    data class OnPick(val point: LocalDate) : BalanceEvent
}
