package com.nivy.transactions.investment

import androidx.compose.runtime.Immutable
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.localDate
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.time.Instant
import java.time.LocalDate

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

/** The ranges that end now an account has: those of a part of it only once it was valued before they start. */
internal fun ValueHistory.offeredRanges(converter: TimeConverter): ImmutableList<ValueRange> =
    listOf(ValueRange.ThreeMonths, ValueRange.Year, ValueRange.All).filter { range ->
        startOf(range, converter)?.let { updates.first().time < it } ?: true
    }.toImmutableList()

/** The range shown for the [picked] one: all of it for one no longer offered, and for a period of all time. */
internal fun ValueHistory.shownRange(picked: ValueRange, converter: TimeConverter): ValueRange = when (picked) {
    is ValueRange.Own -> if (picked.period.isAllTime) ValueRange.All else picked
    else -> picked.takeIf { it in offeredRanges(converter) } ?: ValueRange.All
}

/** The first and last moments of a [range], a period's by the app's [startDayOfMonth]; null for one not picked. */
internal fun ValueHistory.datesOf(
    range: ValueRange,
    startDayOfMonth: Int,
    converter: TimeConverter,
    provider: TimeProvider,
): FromToTimeRange = when (range) {
    is ValueRange.Own -> range.period.toRange(startDayOfMonth, converter, provider)
    else -> FromToTimeRange(startOf(range, converter) ?: updates.first().time, now)
}

/**
 * The part of these [dates] there's something to draw of, from the first update at the earliest to now at the latest;
 * null when they end before the account was valued, or start after now.
 */
internal fun ValueHistory.drawnOf(dates: FromToTimeRange): TimeSpan? {
    val first = updates.first().time
    val from = maxOf(dates.from ?: first, first)
    val to = minOf(dates.to ?: now, now)
    return if (from <= to) TimeSpan(from, to) else null
}

// When a range that ends now starts, a day's first moment; null for all of it, and for one of one's own.
private fun ValueHistory.startOf(range: ValueRange, converter: TimeConverter): Instant? {
    val today = now.localDate(converter)
    val day: LocalDate = when (range) {
        ValueRange.ThreeMonths -> today.minusMonths(MonthsInAQuarter)
        ValueRange.Year -> today.minusYears(1)
        ValueRange.All, is ValueRange.Own -> return null
    }
    return with(converter) { day.atStartOfDay().toUTC() }
}

private const val MonthsInAQuarter = 3L
