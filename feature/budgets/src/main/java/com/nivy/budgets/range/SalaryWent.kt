package com.nivy.budgets.range

import androidx.compose.runtime.Immutable
import com.nivy.budgets.buckets.Bucket
import com.nivy.budgets.buckets.salaryLeftOut
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.ui.component.LeftOutLine
import kotlinx.collections.immutable.ImmutableList
import kotlinx.serialization.Serializable

// Where a range's salary went, part by part and bucket by bucket: what "Where the salary went" shows,
// worked out apart from how it's drawn. An answer keeps it as it is.

/**
 * Where a range's salary went: a bar a part, [bars], a row for each of the [buckets], and one for what
 * no bucket took and wasn't spent, [notSpent]; with what the statistics left out of them, [leftOut].
 */
@Serializable
@Immutable
internal data class SalaryWent(
    val bars: List<SalaryBar>,
    val buckets: List<SalaryBucket>,
    val notSpent: SalaryLeft,
    val leftOut: SalaryLeftOut = SalaryLeftOut(),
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
 * A bucket's row: its [amount], what it comes to [aMonth], and its share of the salary in [tenths] of
 * a percent, as a [BucketTotal] has them.
 */
@Serializable
@Immutable
internal data class SalaryBucket(val bucket: Bucket, val amount: Double, val aMonth: Double?, val tenths: Int?)

/**
 * The row of what no bucket took and wasn't spent: its [amount], below zero once more was spent than
 * there was, what of it the parts [notOver] yet have, and its share of the salary in [tenths] of a
 * percent, as [NotSpent] has them. While the running month [awaitsIncome], no row counts it beside the
 * months whose salary is known.
 */
@Serializable
@Immutable
internal data class SalaryLeft(
    val amount: Double,
    val notOver: NotOver?,
    val tenths: Int?,
    val awaitsIncome: Boolean = false,
)

/**
 * What the statistics left out of a salary's buckets, as [LeftOut] has it: the [income] too while the
 * salary is taken from it, none otherwise.
 */
@Serializable
@Immutable
internal data class SalaryLeftOut(
    val income: Double = 0.0,
    val bills: Double = 0.0,
    val invested: Double = 0.0,
    val withdrawn: Double = 0.0,
) {
    /** A row each, as the month's Salary split has them ([salaryLeftOut]): none of what reads as 0.00. */
    val lines: ImmutableList<LeftOutLine>
        get() = salaryLeftOut(
            LeftOut(income = income, bills = bills, invested = invested, withdrawn = withdrawn),
            fromIncome = true,
        )
}

/** Where the salary of [range] went, each month's a fixed amount, or its income, [salaryFromIncome]. */
internal fun salaryWent(range: BudgetRange, salaryFromIncome: Boolean): SalaryWent {
    val notSpent = notSpent(range)
    val leftOut = range.leftOut
    return SalaryWent(
        bars = range.parts.map { SalaryBar(it.salary, it.salaryStack()) },
        buckets = bucketTotals(range).map { SalaryBucket(it.bucket, it.amount, it.aMonth, it.tenths) },
        notSpent = SalaryLeft(notSpent.amount, notSpent.notOver, notSpent.tenths, range.awaitsIncome),
        leftOut = SalaryLeftOut(
            income = if (salaryFromIncome) leftOut.income else 0.0,
            bills = leftOut.bills,
            invested = leftOut.invested,
            withdrawn = leftOut.withdrawn,
        ),
    )
}
