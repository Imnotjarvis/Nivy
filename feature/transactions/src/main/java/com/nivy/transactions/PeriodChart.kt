package com.nivy.transactions

import androidx.compose.runtime.Immutable
import com.nivy.base.time.TimeConverter
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.chart.chartPoints
import com.nivy.wallet.domain.pure.chart.chartStep
import com.nivy.wallet.domain.pure.data.periodMonths
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.withDayOfMonthSafe
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What came in and went out on a [day], in the page's currency. */
internal data class Flow(val day: LocalDate, val income: Double = 0.0, val expense: Double = 0.0) {
    val moved: Boolean get() = income != 0.0 || expense != 0.0
}

/**
 * A period's money added up a [step] at a time, a point at each step's end: [income] and [expenses]
 * up to the point the period got to, null where the page doesn't draw them. On a category's page,
 * [before] is the period before's, to compare with. What came in and what went out hide by [incomeKind] and
 * [expensesKind].
 */
@Immutable
data class PeriodChart(
    val step: ChartStep,
    /** Each point's first day: all the period's, those ahead of today too. */
    val points: ImmutableList<LocalDate>,
    val income: ImmutableList<Double>?,
    val expenses: ImmutableList<Double>?,
    /** The day the lines get to: today, or the period's last when it's over. */
    val through: LocalDate,
    val before: PeriodBefore? = null,
    val incomeKind: AmountKind = AmountKind.Income,
    val expensesKind: AmountKind = AmountKind.Spending,
)

/** The period before's line, all of it, and what it had come to by its [sameDay], to compare with the period. */
@Immutable
data class PeriodBefore(
    val points: ImmutableList<LocalDate>,
    val addedUp: ImmutableList<Double>,
    val sameDay: LocalDate,
    val bySameDay: Double,
)

/**
 * The period right before [days], as long: as many months when they're whole months, from
 * [startDayOfMonth] or from another day, so that a month's is the month before and a year's the year
 * before, otherwise as many days.
 */
internal fun periodBefore(days: ClosedRange<LocalDate>, startDayOfMonth: Int): ClosedRange<LocalDate> {
    val after = days.endInclusive.plusDays(1)
    val own = periodMonths(days.start, days.endInclusive, startDayOfMonth)
    val months = ChronoUnit.MONTHS.between(days.start, after)
    val start = when {
        own.none { it.cut } ->
            own.first().month.minusMonths(own.size.toLong()).atDay(1).withDayOfMonthSafe(startDayOfMonth)

        months > 0 && days.start.plusMonths(months) == after -> days.start.minusMonths(months)
        else -> days.start.minusDays(ChronoUnit.DAYS.between(days.start, after))
    }
    return start..days.start.minusDays(1)
}

/**
 * An account's chart of [days]: what came in and what went out, added up to [today], or the
 * period's last day when it's over. None before the period starts, or while nothing has moved.
 */
internal fun accountChart(days: ClosedRange<LocalDate>, today: LocalDate, flows: List<Flow>): PeriodChart? {
    if (today < days.start) return null
    val through = minOf(today, days.endInclusive)
    val sofar = flows.filter { it.day in days.start..through }
    if (sofar.none(Flow::moved)) return null
    val step = chartStep(days)
    val points = chartPoints(days, step)
    val last = points.indexOfLast { it <= through }
    return PeriodChart(
        step = step,
        points = points.toImmutableList(),
        income = addedUp(points, last, sofar, Flow::income).toImmutableList(),
        expenses = addedUp(points, last, sofar, Flow::expense).toImmutableList(),
        through = through,
    )
}

/**
 * A category's chart of [days]: what it took out, or brought in when it brings in more, added up to
 * [today], or the period's last day; over [before]'s, the period before's days and what moved in
 * them, when anything did, compared by their [sameDay]: without one, the day as far into them, or
 * their last where they're fewer. None before the period starts, or when nothing moved now or before.
 */
internal fun categoryChart(
    days: ClosedRange<LocalDate>,
    today: LocalDate,
    flows: List<Flow>,
    before: Pair<ClosedRange<LocalDate>, List<Flow>>?,
    sameDay: LocalDate? = null,
): PeriodChart? {
    if (today < days.start) return null
    val through = minOf(today, days.endInclusive)
    val sofar = flows.filter { it.day in days.start..through }
    val earlier = before?.second.orEmpty()
    val all = sofar + earlier
    if (all.none(Flow::moved)) return null
    val income = all.sumOf { it.income } > all.sumOf { it.expense }
    val value: (Flow) -> Double = if (income) Flow::income else Flow::expense
    val step = chartStep(days)
    val points = chartPoints(days, step)
    val line = addedUp(points, points.indexOfLast { it <= through }, sofar, value).toImmutableList()
    return PeriodChart(
        step = step,
        points = points.toImmutableList(),
        income = line.takeIf { income },
        expenses = line.takeIf { !income },
        through = through,
        before = before?.first?.takeIf { earlier.any { value(it) > 0 } }?.let { beforeDays ->
            val beforePoints = chartPoints(beforeDays, step)
            val by = sameDay ?: minOf(
                beforeDays.start.plusDays(ChronoUnit.DAYS.between(days.start, through)),
                beforeDays.endInclusive,
            )
            PeriodBefore(
                points = beforePoints.toImmutableList(),
                addedUp = addedUp(beforePoints, beforePoints.lastIndex, earlier, value).toImmutableList(),
                sameDay = by,
                bySameDay = earlier.filter { it.day <= by }.sumOf(value),
            )
        },
    )
}

/** The days as a range of time, from the first's start to the last's end. */
internal fun ClosedRange<LocalDate>.toTimeRange(converter: TimeConverter): FromToTimeRange = with(converter) {
    FromToTimeRange(
        from = start.atStartOfDay().toUTC(),
        to = endInclusive.plusDays(1).atStartOfDay().toUTC().minusNanos(1),
    )
}

// What [value] of the [flows] came to by the end of each of the [points], to the one at [last].
private fun addedUp(points: List<LocalDate>, last: Int, flows: List<Flow>, value: (Flow) -> Double): List<Double> =
    (0..last).map { index ->
        val next = points.getOrNull(index + 1)
        flows.filter { next == null || it.day < next }.sumOf(value)
    }
