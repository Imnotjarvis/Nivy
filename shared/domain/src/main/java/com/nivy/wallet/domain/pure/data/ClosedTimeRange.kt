package com.nivy.wallet.domain.pure.data

import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.wallet.utils.nivyMinTime
import java.time.Instant
import java.time.LocalDate

data class ClosedTimeRange(
    val from: Instant,
    val to: Instant,
) {
    companion object {
        fun allTimeNivy(
            timeProvider: TimeProvider,
        ): ClosedTimeRange = ClosedTimeRange(
            from = nivyMinTime(),
            to = timeProvider.utcNow(),
        )

        fun to(to: Instant): ClosedTimeRange = ClosedTimeRange(
            from = nivyMinTime(),
            to = to
        )
    }
}

/** The local days from the range's first to its last: for a month's range, the month's days. */
fun ClosedTimeRange.days(timeConverter: TimeConverter): List<LocalDate> = with(timeConverter) {
    val last = to.toLocalDate()
    generateSequence(from.toLocalDate()) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.toList()
}
