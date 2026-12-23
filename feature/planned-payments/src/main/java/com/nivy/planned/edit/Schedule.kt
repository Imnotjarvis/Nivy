package com.nivy.planned.edit

import androidx.annotation.PluralsRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nivy.base.model.IntervalType
import com.nivy.ui.R
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.dayName
import com.nivy.wallet.utils.unbroken
import java.time.LocalDateTime

/** When the plan falls, as its row says it: nothing set yet, one day, or how often from when. */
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

/** When the editor's plan falls: it's set once there's a first date, and an interval or one time. */
internal val EditPlannedScreenState.schedule: ScheduleShown
    get() = scheduleShown(startDate, intervalN, intervalType, oneTime, endDate)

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

/** What the row of a plan's schedule reads: its [name], its [value] and, for a plan that repeats, a [note]. */
internal data class ScheduleWords(val name: String, val value: String, val note: String? = null)

/**
 * The [schedule] in words: "Repeats, Every month" with "From Dec 1, no end" or "From Dec 1 to Nov 30, 2027";
 * "Planned for, Dec 12" for one day, or "Add" for a schedule that isn't set yet.
 */
@Composable
@ReadOnlyComposable
internal fun scheduleWords(schedule: ScheduleShown): ScheduleWords = when (schedule) {
    ScheduleShown.None -> ScheduleWords(
        name = stringResource(R.string.planned_for),
        value = stringResource(R.string.add),
    )
    is ScheduleShown.Once -> ScheduleWords(
        name = stringResource(R.string.planned_for),
        value = dayName(schedule.date.toLocalDate()),
    )
    is ScheduleShown.Repeating -> ScheduleWords(
        name = stringResource(R.string.repeats),
        value = pluralStringResource(everyPlural(schedule.intervalType), schedule.intervalN, schedule.intervalN),
        note = fromUntil(schedule.from, schedule.until),
    )
}

@Composable
@ReadOnlyComposable
private fun fromUntil(from: LocalDateTime, until: LocalDateTime?): String {
    val first = dayLabel(from.toLocalDate()).unbroken()
    return if (until == null) {
        stringResource(R.string.repeats_from, first)
    } else {
        stringResource(R.string.repeats_from_to, first, dayLabel(until.toLocalDate()).unbroken())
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
