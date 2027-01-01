package com.nivy.data.preferences

import java.time.YearMonth

/**
 * The buckets as they're set, in the base currency: the fixed [salary], 0 until it's set, and what's
 * [setAside] of it, an amount, or, when it's set as one, a [share] of the salary, from 0 to 1. With
 * [fromIncome], each month's salary is what comes in that month; the fixed one stays for when it's set
 * again. From the month [carrySince], what a month doesn't spend of its spending money goes to the next;
 * none, it's off.
 */
data class BucketsSettings(
    val salary: Double = 0.0,
    val setAside: Double = 0.0,
    val share: Double? = null,
    val fromIncome: Boolean = false,
    val carrySince: YearMonth? = null,
) {
    /** What's set aside of a month's [salary]: the [share] of it, or the amount. */
    fun setAsideOf(salary: Double): Double = share?.let { it * salary } ?: setAside
}
