package com.nivy.budgets.buckets

import com.nivy.base.time.TimeProvider
import com.nivy.budgets.range.Carried
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.split.MonthSplit
import java.time.YearMonth

// What a month doesn't spend of its spending money carried over to the next, from a month picked:
// the months the buckets' sheet offers, and what the running month's "Spending money left" says of
// it, worked out apart from how they're drawn.

/**
 * The months the sheet offers to carry over from, the latest first, beside Off: from the [running]
 * one back to the first recorded month, [firstMonth], two years back at most, the running one alone
 * without one; and the month picked, [since], when it's outside them, so that it's there to see.
 */
internal fun carryMonths(running: YearMonth, since: YearMonth?, firstMonth: YearMonth?): List<YearMonth> {
    val earliest = maxOf(running.minusMonths(MonthsBack), minOf(firstMonth ?: running, running))
    val first = minOf(earliest, since ?: running)
    val last = maxOf(running, since ?: running)
    return generateSequence(last) { it.minusMonths(1) }.takeWhile { it >= first }.toList()
}

/** The month a period is, as the Budget tab names its months; none for a period that isn't one. */
internal fun TimePeriod.yearMonth(): YearMonth? =
    month?.let { named -> year?.let { YearMonth.of(it, named.monthValue) } }

/** The month running today, as the Budget tab counts its months from [startDayOfMonth]. */
internal fun runningMonth(startDayOfMonth: Int, timeProvider: TimeProvider): YearMonth =
    checkNotNull(TimePeriod.currentMonth(startDayOfMonth, timeProvider).yearMonth())

/**
 * What the running month's "Spending money left" adds while what months don't spend carries over:
 * what the months from [first] to [last] didn't spend, [carried], each one's left added up, below
 * zero once they went over by more than the others kept; and with what this month has left, what
 * there is to spend [inAll].
 */
internal data class CarryLines(val carried: Double, val inAll: Double, val first: YearMonth, val last: YearMonth)

/**
 * The lines of the month [split] splits, carrying over [since] a month, what the months up to this
 * one [carried], named from the month really counted from: on the running month only, carrying over
 * from a month before it. None on another month, with the carry-over off, or while the month waits
 * for its income.
 */
internal fun carryLines(split: MonthSplit, since: YearMonth?, carried: Carried?): CarryLines? {
    val month = YearMonth.from(split.firstDay)
    return when {
        since == null || carried == null || since >= month -> null
        !split.current || awaitsIncome(split) -> null
        else -> CarryLines(
            carried = carried.amount,
            inAll = split.left + carried.amount,
            first = carried.first,
            last = month.minusMonths(1),
        )
    }
}

// Two years of months to pick from.
private const val MonthsBack = 24L
