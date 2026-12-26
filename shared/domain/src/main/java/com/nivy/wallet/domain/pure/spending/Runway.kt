package com.nivy.wallet.domain.pure.spending

import androidx.compose.runtime.Immutable

/**
 * How many months before the current one the runway looks back on: the Balance page's runway averages
 * the spending of those tracked whole ([trackedWhole]), and Insights sends the same.
 */
const val RunwayMonths = 3

/**
 * How many [months] the balance lasts at the [monthly] spending of the last months: their average
 * over the [over] of them that had any.
 */
@Immutable
data class Runway(val months: Double, val monthly: Double, val over: Int)

/** How long [balance] lasts at the average of the months that had spending, or null. */
fun runway(balance: Double, monthlySpending: List<Double>): Runway? {
    val months = monthlySpending.filter { it > 0 }
    if (balance <= 0 || months.isEmpty()) return null
    val monthly = months.average()
    return Runway(months = balance / monthly, monthly = monthly, over = months.size)
}
