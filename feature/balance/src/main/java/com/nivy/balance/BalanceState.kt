package com.nivy.balance

import androidx.compose.runtime.Immutable
import com.nivy.balance.detail.MonthDetail
import com.nivy.wallet.data.model.TimePeriod
import java.time.LocalDate

@Immutable
data class BalanceState(
    val period: TimePeriod,
    // The period whose content the state holds, or null while that of the one picked is on its way.
    val contentPeriod: TimePeriod?,
    val baseCurrencyCode: String,
    val currentBalance: Double,
    // The month in detail: none until the first one is read, and the balance with it.
    val detail: MonthDetail?,
    // The point picked on Spent each day's chart, by its first day: none until a tap picks one.
    val picked: LocalDate? = null,
)
