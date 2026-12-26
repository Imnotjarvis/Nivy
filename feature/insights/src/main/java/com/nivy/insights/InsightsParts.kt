package com.nivy.insights

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.data.model.TimePeriod
import java.time.DayOfWeek
import java.time.Instant
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

// The words Insights' page says things in: its period, a total's unit, what went wrong, when it was asked.

/**
 * The [period]'s words, as its chip names it: "Last 12 months", "November". All time, which the
 * choice of a period makes a range to a day ahead, is "All time": its days start where tracking did.
 */
@Composable
@ReadOnlyComposable
internal fun periodWords(period: TimePeriod): String {
    val range = period.fromToRange
    return if (range != null && range.from == null && range.to?.isAfter(LocalTimeProvider.current.utcNow()) == true) {
        stringResource(R.string.all_time)
    } else {
        period.toDisplayShort(
            startDateOfMonth = LocalPeriodState.current.startDayOfMonth,
            timeConverter = LocalTimeConverter.current,
            timeProvider = LocalTimeProvider.current,
            timeFormatter = LocalTimeFormatter.current,
        )
    }
}

/** The unit a total is of, as words say it: "day", "month", "year". */
@Composable
@ReadOnlyComposable
internal fun unitWord(grouping: InsightsGrouping): String = stringResource(
    when (grouping) {
        InsightsGrouping.Day -> R.string.insights_unit_day
        InsightsGrouping.Month -> R.string.insights_unit_month
        InsightsGrouping.Year -> R.string.insights_unit_year
    },
)

/** The words of what went wrong: its title, and what to do about it, a line each. */
internal fun InsightsFailure.words(): Pair<Int, Int> = when (this) {
    InsightsFailure.Unreachable -> R.string.insights_unreachable to R.string.insights_unreachable_text
    InsightsFailure.TimedOut -> R.string.insights_timed_out to R.string.insights_tap_try_again
    InsightsFailure.KeyRefused -> R.string.insights_key_refused to R.string.insights_key_refused_text
    InsightsFailure.OutOfCredit -> R.string.insights_out_of_credit to R.string.insights_out_of_credit_text
    InsightsFailure.TooManyRequests -> R.string.insights_too_many_requests to R.string.insights_too_many_requests_text
    InsightsFailure.Failed -> R.string.insights_failed to R.string.insights_tap_try_again
    InsightsFailure.Unreadable -> R.string.insights_unreadable to R.string.insights_unreadable_text
    InsightsFailure.NothingPassed -> R.string.insights_no_answer to R.string.insights_no_answer_text
    InsightsFailure.NoKey -> R.string.insights_no_key to R.string.insights_no_key_text
}

/**
 * Words as they are after others: "Shopping a month" as "shopping a month". A name in capitals stays one, and a
 * month's or a weekday's keeps its first, "November shopping".
 */
internal fun String.withinWords(): String {
    val first = takeWhile(Char::isLetter)
    val isDate = first in CalendarNames || first.removeSuffix("s") in CalendarNames
    return if (isDate || getOrNull(1)?.isUpperCase() == true) this else replaceFirstChar { it.lowercase() }
}

// The months and the weekdays as an answer writes them, in English: "November" and "Nov", "Saturday" and "Sat".
private val CalendarNames: Set<String> = listOf(TextStyle.FULL, TextStyle.SHORT).flatMap { style ->
    Month.entries.map { it.getDisplayName(style, Locale.ENGLISH) } +
        DayOfWeek.entries.map { it.getDisplayName(style, Locale.ENGLISH) }
}.toSet()

/** "Dec 17 at 3:05 PM": the day as the settings' date format writes it, the time as the phone's clock does. */
@Composable
@ReadOnlyComposable
internal fun askedWords(at: Instant): String {
    val formatter = LocalTimeFormatter.current
    val converter = LocalTimeConverter.current
    val day = with(formatter) { at.formatLocal(TimeFormatter.Style.DateOnly(includeWeekDay = false)) }
    val time = with(formatter) { with(converter) { at.toLocalTime() }.format() }
    return stringResource(R.string.insights_asked, day, time)
}
