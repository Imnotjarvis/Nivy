package com.nivy.wallet.domain.pure.data

import com.nivy.base.time.TimeConverter
import com.nivy.wallet.utils.withDayOfMonthSafe
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

// A period's months as the app counts them, from the day the person's months start on: Budgets'
// range splits a period by them, and a budget's page adds up a month's budget for each.

/**
 * A month a period touches, [month] by the calendar month it starts in, its days from [monthFirst]
 * to [monthLast], and of them the period's, from [first] to [last].
 */
data class PeriodMonth(
    val month: YearMonth,
    val monthFirst: LocalDate,
    val monthLast: LocalDate,
    val first: LocalDate,
    val last: LocalDate,
) {
    /** How much of the month the period has: 1 for all its days, the share of them for fewer. */
    val months: Double get() = daysFrom(first, last).toDouble() / daysFrom(monthFirst, monthLast)

    /** Whether the period has only some of the month's days. */
    val cut: Boolean get() = first != monthFirst || last != monthLast

    /** The whole month, from its first day's start to its last one's end. */
    fun range(timeConverter: TimeConverter): ClosedTimeRange = with(timeConverter) {
        ClosedTimeRange(from = monthFirst.atStartOfDay().toUTC(), to = monthLast.atTime(LocalTime.MAX).toUTC())
    }
}

/**
 * The month [day] is in, as months starting on [startDayOfMonth] go: a start day past a month's
 * end is its last day, as `TimePeriod.currentMonth` picks today's month.
 */
fun monthOf(day: LocalDate, startDayOfMonth: Int): YearMonth {
    val started = day.dayOfMonth >= minOf(startDayOfMonth, day.lengthOfMonth())
    return YearMonth.from(if (started) day else day.minusMonths(1))
}

/**
 * The months from [first] to [last], both days counted, as months starting on [startDayOfMonth]
 * go: from the one [first] is in to the last that starts by [last], each with the days the period
 * has of it. None when [last] comes before [first].
 */
fun periodMonths(first: LocalDate, last: LocalDate, startDayOfMonth: Int): List<PeriodMonth> {
    if (last.isBefore(first)) return emptyList()
    return generateSequence(monthOf(first, startDayOfMonth)) { it.plusMonths(1) }
        .map { month ->
            val monthFirst = month.atDay(1).withDayOfMonthSafe(startDayOfMonth)
            val monthLast = month.plusMonths(1).atDay(1).withDayOfMonthSafe(startDayOfMonth).minusDays(1)
            PeriodMonth(month, monthFirst, monthLast, maxOf(first, monthFirst), minOf(last, monthLast))
        }
        .takeWhile { !it.monthFirst.isAfter(last) }
        .toList()
}

/** The [count] whole months before the one [day] is in, oldest first, as months starting on [startDayOfMonth] go. */
fun monthsBefore(day: LocalDate, count: Int, startDayOfMonth: Int): List<PeriodMonth> {
    val month = monthOf(day, startDayOfMonth)
    fun start(month: YearMonth) = month.atDay(1).withDayOfMonthSafe(startDayOfMonth)
    return periodMonths(start(month.minusMonths(count.toLong())), start(month).minusDays(1), startDayOfMonth)
}

/**
 * How many months the period from [first] to [last] is, as months starting on [startDayOfMonth]
 * go: each whole month 1, a month the period cuts the share of its days in it.
 */
fun monthsIn(first: LocalDate, last: LocalDate, startDayOfMonth: Int): Double =
    periodMonths(first, last, startDayOfMonth).sumOf { it.months }

/** The days from [first] to [last], both counted. */
fun daysFrom(first: LocalDate, last: LocalDate): Long = ChronoUnit.DAYS.between(first, last) + 1
