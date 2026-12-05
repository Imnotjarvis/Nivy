package com.nivy.budgets.buckets

import androidx.compose.runtime.Immutable
import com.nivy.budgets.BudgetScreenEvent
import kotlin.math.roundToInt

/**
 * The buckets as the sheet sets them, before they're saved: the [salary], and what's set aside of
 * it, as an [amount], or as a [share] of the salary, from 0 to 1, when it's set as one.
 */
@Immutable
internal data class BucketsDraft(val salary: Double, val amount: Double, val share: Double?) {
    /** What's set aside as an amount: set as a share, it follows the salary. */
    val setAside: Double get() = share?.let { it * salary } ?: amount

    /** [amount]'s share of the salary; none until there's a salary. */
    fun shareOf(amount: Double): Double? = if (salary > 0) amount / salary else null

    /** The spending money the salary leaves, less the month's [bills] and [investments]. */
    fun free(bills: Double, investments: Double): Double = salary - bills - investments - setAside

    /** What's set aside as the amount pad takes it: the share in percent, or the amount. */
    val padValue: Double get() = share?.let { it * Hundred } ?: amount

    /** What's set aside, from the amount pad: a share in percent, kept at 100 at most, or an amount. */
    fun withPadValue(value: Double): BucketsDraft =
        if (share != null) copy(share = (value / Hundred).coerceIn(0.0, 1.0)) else copy(amount = value)

    /**
     * What's set aside in its other form, the same part of the salary: an amount becomes its share,
     * in whole percent as the pad takes it, and a share the amount it comes to.
     */
    fun switched(): BucketsDraft = if (share != null) {
        copy(amount = setAside, share = null)
    } else {
        val percent = ((shareOf(amount) ?: 0.0) * Hundred).roundToInt()
        copy(share = (percent / Hundred).coerceIn(0.0, 1.0))
    }

    /** What Save sends: the amount set aside, and its share when it's set as one. */
    fun save(): BudgetScreenEvent.OnSaveBuckets =
        BudgetScreenEvent.OnSaveBuckets(salary = salary, setAside = setAside, share = share)
}

private const val Hundred = 100.0
