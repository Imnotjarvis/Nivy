package com.nivy.wallet.domain.pure.forecast

import com.nivy.wallet.domain.pure.spending.DayAmount
import java.time.LocalDate

/**
 * The lowest of the [balances] planned after the [actualDays], when it's below the last actual one:
 * each balance the one at the end of its day in [days]. The net worth screen's month shows it as the
 * lowest ahead, and Insights sends the same for the rest of this month.
 */
fun lowestAhead(days: List<LocalDate>, balances: List<Double>, actualDays: Int): DayAmount? {
    if (actualDays == 0 || actualDays >= balances.size) return null
    val lowest = (actualDays until balances.size).minBy { balances[it] }
    return if (balances[lowest] < balances[actualDays - 1]) DayAmount(days[lowest], balances[lowest]) else null
}
