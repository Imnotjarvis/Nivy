package com.nivy.balance

import androidx.compose.runtime.Immutable
import com.nivy.balance.detail.MonthDetail
import com.nivy.wallet.data.model.TimePeriod
import java.time.LocalDate

@Immutable
data class BalanceState(
    val period: TimePeriod,
    // The period whose content the state holds in full, or null while another month's content is on
    // its way, the state then a mix of two.
    val contentPeriod: TimePeriod?,
    val baseCurrencyCode: String,
    val currentBalance: Double,
    val plannedPaymentsAmount: Double,
    val balanceAfterPlannedPayments: Double,
    // The day the planned payments are counted to, the period's last; null until they're counted.
    val plannedBy: LocalDate? = null,
    // The month in detail, once loaded.
    val detail: MonthDetail? = null,
    // The point picked on Spent each day's chart, by its first day: none until a tap picks one.
    val picked: LocalDate? = null,
)
