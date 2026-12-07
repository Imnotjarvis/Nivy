package com.nivy.planned.edit

import androidx.annotation.PluralsRes
import com.nivy.base.model.IntervalType
import com.nivy.ui.R
import java.time.LocalDateTime

/** Whether the plan has a schedule: a first date, and an interval or one time. */
fun hasRecurringRule(
    startDate: LocalDateTime?,
    intervalN: Int?,
    intervalType: IntervalType?,
    oneTime: Boolean,
): Boolean {
    return startDate != null &&
        ((intervalN != null && intervalType != null) || oneTime)
}

/** What the plan's schedule chip says: nothing set yet, one date, or how often from when. */
internal sealed interface ScheduleShown {
    data object None : ScheduleShown

    data class Once(val date: LocalDateTime) : ScheduleShown

    // Every [intervalN] [intervalType]s from [from], up to [until] when it ends.
    data class Repeating(
        val intervalN: Int,
        val intervalType: IntervalType,
        val from: LocalDateTime,
        val until: LocalDateTime?,
    ) : ScheduleShown
}

/** The schedule chip of a plan with these settings, as [hasRecurringRule] reads them. */
internal fun scheduleShown(
    startDate: LocalDateTime?,
    intervalN: Int?,
    intervalType: IntervalType?,
    oneTime: Boolean,
    endDate: LocalDateTime?,
): ScheduleShown {
    val start = startDate ?: return ScheduleShown.None
    return when {
        oneTime -> ScheduleShown.Once(start)
        intervalN != null && intervalType != null -> ScheduleShown.Repeating(intervalN, intervalType, start, endDate)
        else -> ScheduleShown.None
    }
}

/** How often a plan repeats, said as "Every month" or "Every 2 weeks": the plural for its [type]. */
@PluralsRes
internal fun everyPlural(type: IntervalType): Int = when (type) {
    IntervalType.DAY -> R.plurals.every_days
    IntervalType.WEEK -> R.plurals.every_weeks
    IntervalType.MONTH -> R.plurals.every_months
    IntervalType.YEAR -> R.plurals.every_years
}
