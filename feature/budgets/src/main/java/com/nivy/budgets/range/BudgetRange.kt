package com.nivy.budgets.range

import androidx.compose.runtime.Immutable
import com.nivy.data.model.Budget
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.domain.pure.split.CategorySpend
import com.nivy.wallet.domain.pure.split.MonthSplit
import kotlinx.collections.immutable.ImmutableList
import java.time.LocalDate

/**
 * A period that isn't a month, as the Budget tab shows it: the salary's buckets a month at a time,
 * or a year at a time past three years of months. Amounts in the base currency.
 */
@Immutable
data class BudgetRange(
    /** How long each of the [parts] is: a month, or a year. */
    val step: ChartStep,
    val parts: ImmutableList<RangePart>,
    /** What was spent by choice over the range, by category, most first. */
    val whereItWent: ImmutableList<CategorySpend>,
    /** Each budget, in the budgets' order, with what each of the [parts] spent of it. */
    val budgets: ImmutableList<BudgetSpent>,
    /** The range a month at a time, whatever the [step]: with a month's step, the [parts] themselves. */
    val months: ImmutableList<RangePart> = parts,
    /** What its months left out of the statistics, added up: each month's [MonthSplit.leftOut]. */
    val leftOut: LeftOut = LeftOut(),
) {
    /** Whether its running month waits for its income. */
    val awaitsIncome: Boolean get() = months.any { it.started && it.awaitsIncome }

    /** Whether there's a salary to split: one set for a part of it, or, [fromIncome], each month's income. */
    fun hasSalary(fromIncome: Boolean): Boolean = fromIncome || parts.any { it.salary > 0 }
}

/**
 * A month of the range, or a year of it: what of it lies in the range, from [first] to [last].
 * [months] is how many months that is: 1 for a whole month, less for one the range cuts, up to 12
 * for a year. What a month has, the salary, what's set aside and a budget's amount, the part has
 * that many times. [elapsed] of its months are gone by today: all of them once it's over, none
 * before it starts. [whole] parts, none of them cut by the range and all of them gone, are the ones
 * counted and compared; the others are light-filled or outlined (BarLook). A part is [running]
 * while today is in it, its last day too (a year, while one of its months is), and [cut] when the
 * range starts after its first day or ends before its last (a year, when one of its months is).
 */
@Immutable
data class RangePart(
    val first: LocalDate,
    val last: LocalDate,
    val months: Double,
    val elapsed: Double,
    val whole: Boolean,
    val salary: Double,
    /** The planned payments paid in it, and those still due. */
    val bills: Double,
    /** What was moved to investments in it, and what's still planned. */
    val investments: Double,
    val setAside: Double,
    /** What was spent by choice. */
    val spent: Double,
    val running: Boolean = false,
    val cut: Boolean = false,
    /**
     * Its spending money while a month of it waits for its income, its salary, as far as it's known: for
     * that month what it has spent so far, so that nothing of it is left or over only because its income
     * isn't in yet; for a year, its months' added up. Null while none of them waits.
     */
    val freeBeforeIncome: Double? = null,
) {
    /** The part's spending money: the salary less the other buckets. */
    val free: Double get() = freeBeforeIncome ?: (salary - bills - investments - setAside)

    /** Whether a month of it waits for its income, as that month's own page says. */
    val awaitsIncome: Boolean get() = freeBeforeIncome != null

    /** What's left of it: below zero once more was spent than was free. */
    val left: Double get() = free - spent

    /** Whether all of its months are gone, and today isn't one of its days. */
    val over: Boolean get() = elapsed >= months && !running

    /** Whether some of it is gone: a part still to come has none. */
    val started: Boolean get() = elapsed > 0
}

/** What each of a range's parts spent of a [budget], whose amount is a month's. */
@Immutable
data class BudgetSpent(val budget: Budget, val spent: ImmutableList<Double>)
