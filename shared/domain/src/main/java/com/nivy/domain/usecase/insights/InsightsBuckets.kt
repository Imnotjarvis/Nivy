package com.nivy.domain.usecase.insights

import com.nivy.base.model.DateDisplayFormat
import com.nivy.wallet.domain.pure.data.monthOf
import com.nivy.wallet.domain.pure.data.periodMonths
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** How Insights groups a period's totals: a total a day, a month or a year, each total a bucket. */
enum class InsightsGrouping(val key: String) {
    Day("day"),
    Month("month"),
    Year("year");

    companion object {
        /** By day up to 92 days, by month up to three years (1,096 days), by year beyond. */
        fun of(days: Long): InsightsGrouping = when {
            days <= DayGroupingDays -> Day
            days <= MonthGroupingDays -> Month
            else -> Year
        }

        private const val DayGroupingDays = 92L
        private const val MonthGroupingDays = 1_096L
    }
}

/**
 * The days of a period whose totals Insights sends, [first] to [last]: as chosen, but from where
 * tracking started, the first paid transaction's day, when the period starts before it. None when
 * [last] comes before [first].
 */
data class InsightsPeriod(val first: LocalDate, val last: LocalDate) {
    /** How many days it has. */
    val days: Long get() = if (last.isBefore(first)) 0 else ChronoUnit.DAYS.between(first, last) + 1
}

/**
 * A bucket of a period's totals: its [key] ("2026-11-28", "2026-11" or "2026"), its [name] as the
 * page writes it, and the days of it the period has, [first] to [last]. [finished] once its last
 * day is gone, and [whole] when the period has all its days.
 */
data class InsightsBucket(
    val key: String,
    val name: String,
    val first: LocalDate,
    val last: LocalDate,
    val finished: Boolean,
    val whole: Boolean,
) {
    /** Counted in the averages: finished, and all of it in the period. */
    val counted: Boolean get() = finished && whole
}

/**
 * The buckets of the days from [first] to [last], oldest first: days, months that start on
 * [startDayOfMonth] as Balance's do, or calendar years, as [grouping] says. Days are named in the
 * person's [dateFormat], as of [today].
 */
fun insightsBuckets(
    first: LocalDate,
    last: LocalDate,
    grouping: InsightsGrouping,
    startDayOfMonth: Int,
    today: LocalDate,
    dateFormat: DateDisplayFormat,
): List<InsightsBucket> {
    if (last.isBefore(first)) return emptyList()
    val names = BucketNames(today, dateFormat)
    return when (grouping) {
        InsightsGrouping.Day -> generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.map { day ->
            InsightsBucket(day.toString(), names.day(day), day, day, finished = day.isBefore(today), whole = true)
        }.toList()

        InsightsGrouping.Month -> periodMonths(first, last, startDayOfMonth).map { month ->
            InsightsBucket(
                key = month.month.toString(),
                name = if (startDayOfMonth == 1) {
                    names.month(month.month.atDay(1))
                } else {
                    names.days(month.monthFirst, month.monthLast)
                },
                first = month.first,
                last = month.last,
                finished = month.monthLast.isBefore(today),
                whole = !month.cut,
            )
        }

        InsightsGrouping.Year -> (first.year..last.year).map { year ->
            val start = LocalDate.of(year, Month.JANUARY, 1)
            val end = LocalDate.of(year, Month.DECEMBER, LastDayOfYear)
            InsightsBucket(
                key = year.toString(),
                name = year.toString(),
                first = maxOf(first, start),
                last = minOf(last, end),
                finished = end.isBefore(today),
                whole = !first.isAfter(start) && !last.isBefore(end),
            )
        }
    }
}

/** The key of the bucket [day] is in, as [insightsBuckets] makes them. */
fun bucketKey(day: LocalDate, grouping: InsightsGrouping, startDayOfMonth: Int): String = when (grouping) {
    InsightsGrouping.Day -> day.toString()
    InsightsGrouping.Month -> monthOf(day, startDayOfMonth).toString()
    InsightsGrouping.Year -> day.year.toString()
}

/**
 * Names as the app writes them, in English: a day in the person's date format, its year left out
 * in this year where the format does; a month whole, its year after it in another year
 * ("November 2025"); a weekday whole.
 */
class BucketNames(private val today: LocalDate, private val dateFormat: DateDisplayFormat) {
    /** [day] in the date format: "Nov 28", or "Nov 28, 2025" in another year. */
    fun day(day: LocalDate, withYear: Boolean = false): String {
        val thisYear = day.year == today.year && !withYear
        return day.format(DateTimeFormatter.ofPattern(dateFormat.pattern(currentYear = thisYear), Locale.ENGLISH))
    }

    /**
     * The days from [first] to [last], a month that starts on another day than the 1st: both
     * years written whenever the first has one ("Dec 25, 2025 - Jan 24, 2026").
     */
    fun days(first: LocalDate, last: LocalDate): String {
        val firstHasYear = first.year != today.year
        return "${day(first)} - ${day(last, withYear = firstHasYear)}"
    }

    /** The month [day] is in: "November", or "November 2025" in another year. */
    fun month(day: LocalDate): String {
        val name = day.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        return if (day.year == today.year) name else "$name ${day.year}"
    }

    /** [weekday] whole: "Saturday". */
    fun weekday(weekday: DayOfWeek): String = weekday.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
}

private const val LastDayOfYear = 31
