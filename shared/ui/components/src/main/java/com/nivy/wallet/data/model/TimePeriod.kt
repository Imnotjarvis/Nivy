package com.nivy.wallet.data.model

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.stringResource
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.domain.pure.data.monthOf
import com.nivy.wallet.domain.pure.data.wholeMonth
import com.nivy.wallet.ui.component.monthName
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.formatLocal
import com.nivy.ui.R
import java.time.Duration
import java.time.LocalTime
import java.time.YearMonth

@Immutable
data class TimePeriod(
    val month: Month? = null,
    val year: Int? = null,
    val fromToRange: FromToTimeRange? = null,
    val lastNRange: LastNTimeRange? = null,
) {
    companion object {
        /** This month, as months starting on [startDayOfMonth] go. */
        fun currentMonth(startDayOfMonth: Int, timeProvider: TimeProvider): TimePeriod =
            monthOf(timeProvider.localDateNow(), startDayOfMonth).period()

        /** All time: a range with no first day, up to this time tomorrow, to take in what's dated later today. */
        fun allTime(timeProvider: TimeProvider) = TimePeriod(fromToRange = allTimeRange(timeProvider))

        private fun allTimeRange(timeProvider: TimeProvider) =
            FromToTimeRange(from = null, to = timeProvider.utcNow().plus(Duration.ofDays(1)))
    }

    /**
     * Whether it's [allTime], whenever it was picked: a range with no first day, and no last one that anyone
     * picked, as that's up to its day's last moment, in any time zone.
     */
    val isAllTime: Boolean
        get() = fromToRange != null && fromToRange.from == null && fromToRange.to?.nano != LocalTime.MAX.nano

    /**
     * What a total of this [kind] over the period is, on a page that shows what came in, what went out and
     * what they come to: since the first transaction, over [allTime] or up to a day picked with no first one,
     * that's a balance too, so any of them would tell one.
     */
    fun totalKind(kind: AmountKind): AmountKind =
        if (fromToRange != null && fromToRange.from == null) AmountKind.Mixed else kind

    fun isValid(): Boolean =
        month != null || fromToRange != null || lastNRange != null && lastNRange.periodN > 0

    /** The month it is, this year's without a year of its own; null for a period that isn't one. */
    fun yearMonth(timeProvider: TimeProvider): YearMonth? =
        month?.let { YearMonth.of(year ?: timeProvider.localDateNow().year, it.monthValue) }

    /** Its first and last moments: all time's end is a day from now, not from when it was picked. */
    fun toRange(
        startDateOfMonth: Int,
        timeConverter: TimeConverter,
        timeProvider: TimeProvider,
    ): FromToTimeRange {
        fun whole(month: YearMonth, startDayOfMonth: Int): FromToTimeRange =
            wholeMonth(month, startDayOfMonth).range(timeConverter).let { FromToTimeRange(it.from, it.to) }

        val month = yearMonth(timeProvider)
        return when {
            month != null -> whole(month, startDateOfMonth)
            isAllTime -> allTimeRange(timeProvider)
            fromToRange != null -> fromToRange
            lastNRange != null -> FromToTimeRange(from = lastNRange.fromDate(timeProvider), to = timeProvider.utcNow())
            else -> whole(YearMonth.from(timeProvider.localDateNow()), startDayOfMonth = 1)
        }
    }

    /**
     * Its name: a month's, its first and last days, "All time" or "Last 3 months"; or as a sentence has it
     * ([inSentence]), "the last 3 months". A month of this year is "Nov" where room is short ([shortMonth]).
     */
    @Composable
    @ReadOnlyComposable
    fun toDisplay(inSentence: Boolean = false, shortMonth: Boolean = false): String = when {
        month != null -> monthOrDays(shortMonth)
        isAllTime -> stringResource(if (inSentence) R.string.all_time_in_a_sentence else R.string.all_time)
        fromToRange != null -> days()
        lastNRange != null -> "${if (inSentence) "the last" else "Last"} ${lastNRange.forDisplay()}"
        // No period picked: toRange takes this month.
        inSentence -> days()
        else -> "Custom"
    }

    // Its first and last days.
    @Composable
    @ReadOnlyComposable
    private fun days(): String =
        toRange(LocalPeriodState.current.startDayOfMonth, LocalTimeConverter.current, LocalTimeProvider.current)
            .toDisplay(LocalTimeFormatter.current)

    /**
     * This year's month by its name, short where room is ("Nov"), and another year's short and then the
     * year, as English writes them ("Jan 2023"); its days where months start on another day than the 1st.
     */
    @Composable
    @ReadOnlyComposable
    private fun monthOrDays(shortMonth: Boolean): String {
        val timeProvider = LocalTimeProvider.current
        val month = yearMonth(timeProvider).takeIf { LocalPeriodState.current.startDayOfMonth == 1 } ?: return days()
        return when {
            month.year != timeProvider.localDateNow().year -> month.atDay(1).formatLocal("MMM yyyy")
            shortMonth -> month.atDay(1).formatLocal("MMM")
            else -> monthName(month)
        }
    }
}

/** This month as the app's period: its days go from the day months start on. */
fun YearMonth.period(): TimePeriod = TimePeriod(month = Month.fromMonthValue(monthValue), year = year)
