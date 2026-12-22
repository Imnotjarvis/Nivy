package com.nivy.budgets.buckets

import androidx.compose.runtime.Immutable
import com.nivy.base.kotlinxserilzation.KSerializerYearMonth
import com.nivy.base.time.TimeProvider
import com.nivy.domain.usecase.split.Carried
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.split.MonthSplit
import kotlinx.serialization.Serializable
import java.time.Month
import java.time.YearMonth

// What a month doesn't spend of its spending money carried over to the next, from a month picked:
// the months the buckets' sheet offers, and what the running month's "Spending money left" and its
// "Left a day" say of it, worked out apart from how they're drawn.

/**
 * The months the buckets' sheet's picker offers to carry over from, [first] to [last], and the month
 * [picked], when one is, pickable wherever it is so that it's there to see and keep.
 */
internal data class CarryChoices(val first: YearMonth, val last: YearMonth, val picked: YearMonth?) {
    /** The years the picker steps through: those of the months offered, and the picked one's. */
    val years: IntRange
        get() = minOf(first, picked ?: first).year..maxOf(last, picked ?: last).year

    /**
     * The year the picker opens on: that of the month picked [now], on the sheet before it's saved,
     * or the running one's while it's off.
     */
    fun openYear(now: YearMonth?): Int = (now ?: last).year

    /** Whether [month] can be picked: one of those offered, or the one picked. */
    fun canPick(month: YearMonth): Boolean = month in first..last || month == picked

    /** Whether [year] has months after the last one offered, the running one: months still to come. */
    fun hasMonthsToCome(year: Int): Boolean = YearMonth.of(year, Month.DECEMBER) > last
}

/**
 * The months to carry over from: from the first recorded month, [firstMonth], two years back at most,
 * to the [running] one, the running one alone without a first month, or one after it; and [since],
 * the month picked, wherever it is.
 */
internal fun carryChoices(running: YearMonth, since: YearMonth?, firstMonth: YearMonth?): CarryChoices =
    CarryChoices(
        first = maxOf(running.minusMonths(MonthsBack), minOf(firstMonth ?: running, running)),
        last = running,
        picked = since,
    )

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
@Serializable
@Immutable
internal data class CarryLines(
    val carried: Double,
    val inAll: Double,
    @Serializable(with = KSerializerYearMonth::class) val first: YearMonth,
    @Serializable(with = KSerializerYearMonth::class) val last: YearMonth,
)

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

/**
 * What the running month's "Left a day" says while what earlier months didn't spend carries over:
 * what's left [aDay] for each day still to come, below zero once nothing is, and this month's own,
 * [own]. What they saved is a cushion, not more to spend each day: it stays this month's own, and
 * what they saved has a line of its own. What they went over counts in full, [inAll]: all there is
 * in all over the days left, with this month's own under it.
 */
internal data class CarriedADay(val aDay: Double, val own: Double, val inAll: Boolean)

/** "Left a day" with what the months before carried, [carry]: none from the month's last day, as for its own. */
internal fun carriedADay(split: MonthSplit, carry: CarryLines): CarriedADay? {
    val own = split.leftADay ?: return null
    val aDay = split.leftADayWith(carry.carried) ?: return null
    return CarriedADay(aDay = aDay, own = own, inAll = carry.carried < 0)
}

// Two years of months to pick from.
private const val MonthsBack = 24L
