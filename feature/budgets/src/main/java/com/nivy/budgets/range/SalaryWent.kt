package com.nivy.budgets.range

import androidx.compose.runtime.Immutable
import com.nivy.budgets.buckets.Bucket
import com.nivy.wallet.domain.pure.data.LeftOut
import kotlinx.serialization.Serializable

// Where a range's salary went, part by part and bucket by bucket: what "Where the salary went" shows,
// worked out apart from how it's drawn. An answer keeps it as it is.

/**
 * Where a range's salary went: a bar a part, [bars], a row for each of the [buckets], and one for what
 * no bucket took and wasn't spent, [notSpent]; with what the statistics left out of them, [leftOut]: its
 * income too while the salary is taken from it, none otherwise.
 */
@Serializable
@Immutable
internal data class SalaryWent(
    val bars: List<SalaryBar>,
    val buckets: List<SalaryBucket>,
    val notSpent: SalaryLeft,
    val leftOut: LeftOut = LeftOut(),
) {
    /** The salary of all the parts together. */
    val salary: Double get() = bars.sumOf { it.salary }
}

/** A part's [salary], and the [stack] of what it went to, in the order the buckets come out of it. */
@Serializable
@Immutable
internal data class SalaryBar(val salary: Double, val stack: List<Double>) {
    init {
        require(stack.size == Bucket.entries.size) { "A bar stacks each of the buckets" }
    }

    /** What went out alone: without the [salary], and with nothing in what's set aside of it. */
    fun outOnly(): SalaryBar = SalaryBar(
        salary = 0.0,
        stack = stack.mapIndexed { index, amount -> if (index == Bucket.SetAside.ordinal) 0.0 else amount },
    )
}

/**
 * A bucket over the range: its [amount], what it comes to [aMonth], and [tenths], its share of the
 * salary as it's written, in tenths of a percent ([salaryTenths]).
 */
@Serializable
@Immutable
internal data class SalaryBucket(val bucket: Bucket, val amount: Double, val aMonth: Double?, val tenths: Int?)

/**
 * Of the range's salary, what no bucket took and wasn't spent: its [amount], below zero once more was
 * spent than there was. Above zero, what the parts not finished yet have left of it, [notOver], when
 * that's above zero too and part of it: after parts that went over, the running one can have more left
 * than there is in all. [tenths] is its share of the salary, as far as it went either way, as it's
 * written, in tenths of a percent ([salaryTenths]). While the running month [awaitsIncome], no row
 * counts it beside the months whose salary is known.
 */
@Serializable
@Immutable
internal data class SalaryLeft(
    val amount: Double,
    val notOver: NotOver?,
    val tenths: Int?,
    val awaitsIncome: Boolean = false,
)

/** What the parts not finished yet have left: the running one's alone, or with parts still [toCome]. */
@Serializable
@Immutable
internal data class NotOver(val amount: Double, val toCome: Boolean)

/** Where the salary of [range] went, each month's a fixed amount, or its income, [salaryFromIncome]. */
internal fun salaryWent(range: BudgetRange, salaryFromIncome: Boolean): SalaryWent = SalaryWent(
    bars = range.parts.map { SalaryBar(it.salary, it.salaryStack()) },
    buckets = bucketTotals(range),
    notSpent = notSpent(range),
    leftOut = range.leftOut.run { copy(spending = 0.0, income = if (salaryFromIncome) income else 0.0) },
)
