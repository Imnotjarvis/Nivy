package com.nivy.wallet.domain.pure.chart

import java.time.LocalDate

/** How far apart a period chart's points are: a day, a month or a year, as long as the period is. */
enum class ChartStep { Day, Month, Year }

/** The step for a period of [days]: a day up to 3 months long, a month up to 3 years, then a year. */
fun chartStep(days: ClosedRange<LocalDate>): ChartStep = when {
    days.endInclusive <= days.start.plusMonths(DayStepsUpToMonths) -> ChartStep.Day
    days.endInclusive <= days.start.plusYears(MonthStepsUpToYears) -> ChartStep.Month
    else -> ChartStep.Year
}

/** Each step's first day in [days]: the first day, then each day, month or year that starts in them. */
fun chartPoints(days: ClosedRange<LocalDate>, step: ChartStep): List<LocalDate> =
    generateSequence(days.start) { point ->
        when (step) {
            ChartStep.Day -> point.plusDays(1)
            ChartStep.Month -> point.withDayOfMonth(1).plusMonths(1)
            ChartStep.Year -> point.withDayOfYear(1).plusYears(1)
        }
    }.takeWhile { it <= days.endInclusive }.toList()

private const val DayStepsUpToMonths = 3L
private const val MonthStepsUpToYears = 3L
