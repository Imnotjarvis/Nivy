package com.nivy.wallet.data.model

import androidx.compose.runtime.Immutable
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.wallet.utils.nivyMinTime
import com.nivy.wallet.utils.nivyMaxTime
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.days
import com.nivy.wallet.domain.pure.transaction.startOfToday
import java.time.Instant
import java.time.LocalDate

@Immutable
data class FromToTimeRange(
    val from: Instant?,
    val to: Instant?,
) {
    fun from(): Instant =
        from ?: nivyMinTime()

    fun to(): Instant =
        to ?: nivyMaxTime()

    fun upcomingFrom(
        timeProvider: TimeProvider
    ): Instant {
        val startOfToday = startOfToday(timeProvider)
        return if (includes(startOfToday)) startOfToday else from()
    }

    fun overdueTo(
        timeProvider: TimeProvider
    ): Instant {
        val startOfToday = startOfToday(timeProvider)
        return if (includes(startOfToday)) startOfToday else to()
    }

    /** The local days from the range's first to its last: for a range with both ends, as a month's. */
    fun days(timeConverter: TimeConverter): List<LocalDate> = toCloseTimeRange().days(timeConverter)

    /** Both ends included: a period's first and last moments belong to it. */
    fun includes(dateTime: Instant): Boolean =
        !dateTime.isBefore(from()) && !dateTime.isAfter(to())

    /**
     * The range by its first and last days, as the settings' date format writes them: this year's
     * without their year, except a last day after a first day that has its year, "Jan 1, 2017 - Dec
     * 31, 2026", so that both ends say which year they're in. A single day is written once, and
     * with one end, "From" or "To" it.
     */
    fun toDisplay(
        timeFormatter: TimeFormatter
    ): String = with(timeFormatter) {
        val style = TimeFormatter.Style.DateOnly(includeWeekDay = false)
        when {
            from != null && to != null -> {
                val first = from.formatLocal(style)
                val firstHasYear = first == from.formatLocal(style.copy(withYear = true))
                val last = to.formatLocal(style.copy(withYear = firstHasYear))
                if (first == last) first else "$first - $last"
            }

            from != null && to == null -> {
                "From ${from.formatLocal(style)}"
            }

            from == null && to != null -> {
                "To ${to.formatLocal(style)}"
            }

            else -> {
                "Range"
            }
        }
    }
}

/**
 * The days of the range: from its first, or, without one, the first day anything moved, [first];
 * to its last, or today without one. None without a first day, nor for a single one: a line goes
 * from one day to another.
 */
fun FromToTimeRange.chartDays(
    first: LocalDate?,
    today: LocalDate,
    converter: TimeConverter,
): ClosedRange<LocalDate>? = with(converter) {
    val start = from?.toLocalDate() ?: first ?: return null
    val end = to?.toLocalDate() ?: today
    (start..end).takeIf { start < end }
}

fun FromToTimeRange.toCloseTimeRange(): ClosedTimeRange {
    return ClosedTimeRange(
        from = from ?: nivyMinTime(),
        to = to ?: nivyMaxTime()
    )
}

fun FromToTimeRange.toUTCCloseTimeRange(): ClosedTimeRange {
    return ClosedTimeRange(
        from = from ?: nivyMinTime(),
        to = to ?: nivyMaxTime()
    )
}
