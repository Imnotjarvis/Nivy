package com.nivy.piechart

import androidx.compose.runtime.Immutable
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/**
 * How much more the shown month comes to than the one before, [month], or, below zero, how much less,
 * in the base currency. While the shown month runs, only the same days of both count: up to today, and
 * up to [sameDay] of the month before. Null once it's finished: then all of both count.
 */
@Immutable
data class ChangeFromBefore(
    val amount: Double,
    val month: YearMonth,
    val sameDay: LocalDate?,
)

/**
 * The month before the one shown, [month], to compare the two: [whole], all of it, and what of each
 * counts, [now] of the one shown and [then] of the one before. [sameDay] is as [ChangeFromBefore]'s.
 */
data class MonthBefore(
    val month: YearMonth,
    val whole: FromToTimeRange,
    val now: FromToTimeRange,
    val then: FromToTimeRange,
    val sameDay: LocalDate?,
)

/**
 * The month before [period]'s, as months starting on [startDayOfMonth] go. A running month counts up to
 * today, and the one before up to the day as far into it, or to its last where it's shorter, as a
 * category's page counts them. None for a month to come, nor for a period that isn't a month.
 */
internal fun monthBefore(
    period: TimePeriod,
    startDayOfMonth: Int,
    timeConverter: TimeConverter,
    timeProvider: TimeProvider,
): MonthBefore? {
    val today = timeProvider.localDateNow()
    val month = period.month?.let { YearMonth.of(period.year ?: today.year, it.monthValue) } ?: return null
    fun YearMonth.range() = period().toRange(startDayOfMonth, timeConverter, timeProvider)
    fun FromToTimeRange.through(day: LocalDate) = copy(to = with(timeConverter) { day.atTime(LocalTime.MAX).toUTC() })

    val shown = month.range()
    val before = month.minusMonths(1)
    val whole = before.range()
    val days = shown.days(timeConverter)
    return when {
        today < days.first() -> null
        today > days.last() -> MonthBefore(before, whole = whole, now = shown, then = whole, sameDay = null)
        else -> {
            val beforeDays = whole.days(timeConverter)
            val sameDay = beforeDays.getOrElse(days.indexOf(today)) { beforeDays.last() }
            MonthBefore(before, whole, now = shown.through(today), then = whole.through(sameDay), sameDay = sameDay)
        }
    }
}

/** This month as the app's period. */
internal fun YearMonth.period() = TimePeriod(month = Month.fromMonthValue(monthValue), year = year)
