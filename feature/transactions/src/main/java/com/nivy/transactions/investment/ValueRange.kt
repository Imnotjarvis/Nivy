package com.nivy.transactions.investment

import androidx.compose.runtime.Immutable
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.localDate
import com.nivy.base.time.startOf
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.data.NivyCurrency
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.time.Instant

/** How far back an investment's value is drawn: [All] of it until another is picked. */
@Immutable
sealed interface ValueRange {
    /** The last three months, to the day. */
    data object ThreeMonths : ValueRange

    /** The last year, to the day. */
    data object Year : ValueRange

    /** Since the first update. */
    data object All : ValueRange

    /** A [period] of one's own, picked as the app's is. */
    data class Own(val period: TimePeriod) : ValueRange
}

/**
 * All that an investment's page shows of its value over a [range], of those [offered] and one of one's own: its
 * [graph], and the [finding] under it. [dates] are the graph's ends or, where there's nothing to draw and so no graph,
 * those picked, null for one that wasn't.
 */
@Immutable
internal data class RangeShown(
    val range: ValueRange,
    val offered: ImmutableList<ValueRange>,
    val dates: FromToTimeRange,
    val graph: ValueGraph?,
    val finding: ValueFinding,
)

/**
 * What's shown for the range [picked]: all of it for one that's no longer offered, and for a period of all time.
 * [yearly] is the return a year since the account's start ([yearlyReturn]), [currency] the amounts', which says what's
 * too small to show, and [startDayOfMonth] the app's.
 */
internal fun ValueHistory.shown(
    picked: ValueRange,
    yearly: Double?,
    currency: NivyCurrency?,
    startDayOfMonth: Int,
    converter: TimeConverter,
    provider: TimeProvider,
): RangeShown {
    val first = updates.first().time
    val offered = offeredRanges(converter)
    val period = (picked as? ValueRange.Own)?.period?.takeUnless { it.isAllTime }
    val range = if (period != null || picked in offered) picked else ValueRange.All
    val dates = period?.toRange(startDayOfMonth, converter, provider)
        ?: FromToTimeRange(startOf(range, converter) ?: first, now)
    // There's something to draw from the first update at the earliest to now at the latest.
    val from = maxOf(dates.from ?: first, first)
    val to = minOf(dates.to ?: now, now)
    val drawn = TimeSpan(from, to).takeIf { from <= to }
    return RangeShown(
        range = range,
        offered = offered,
        dates = if (drawn != null) FromToTimeRange(from, to) else dates,
        graph = drawn?.let { graph(from, to, currency) },
        finding = finding(range, drawn, yearly, converter),
    )
}

/** The ranges that end now an account has: those of a part of it only once it was valued before they start. */
internal fun ValueHistory.offeredRanges(converter: TimeConverter): ImmutableList<ValueRange> =
    listOf(ValueRange.ThreeMonths, ValueRange.Year, ValueRange.All).filter { range ->
        startOf(range, converter)?.let { updates.first().time < it } ?: true
    }.toImmutableList()

// When a range that ends now starts, a day's first moment; null for all of it, and for one of one's own.
private fun ValueHistory.startOf(range: ValueRange, converter: TimeConverter): Instant? {
    val today = now.localDate(converter)
    val day = when (range) {
        ValueRange.ThreeMonths -> today.minusMonths(MonthsInAQuarter)
        ValueRange.Year -> today.minusYears(1)
        ValueRange.All, is ValueRange.Own -> return null
    }
    return converter.startOf(day)
}

private const val MonthsInAQuarter = 3L
