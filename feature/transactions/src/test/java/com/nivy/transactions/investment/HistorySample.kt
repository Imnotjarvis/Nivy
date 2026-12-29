package com.nivy.transactions.investment

import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.StandardTimeConverter
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** What the histories of invented accounts are made of: moves and updates dated by their day, at 10 in UTC. */
internal object HistorySample {
    /** November 24, 2026, noon, in UTC. */
    val Now = clock("2026-11-24T12:00")
    val Utc = StandardTimeConverter(Now)

    /** Within half a cent. */
    const val Cent = 0.005

    /** Within a millionth, for a return. */
    const val Tiny = 1e-6

    /** A [day]'s 10 in the morning, or the time written after it: "2026-11-24T18:30:00Z". */
    fun at(day: String): Instant = Instant.parse(if ('T' in day) day else "${day}T10:00:00Z")

    fun update(day: String, value: Double, cash: Double = 0.0) = ValueUpdate(at(day), value, cash)

    fun move(day: String, amount: Double) = Move(at(day), amount)

    fun history(
        moves: List<Move>,
        updates: List<ValueUpdate>,
        clock: FixedTimeProvider = Now,
    ): ValueHistory = valueHistory(updates, moves, clock.utcNow())

    /** The same [many] times over. */
    fun ValueHistory.times(many: Int) = history(
        moves = moves.map { it.copy(amount = it.amount * many) },
        updates = updates.map { it.copy(value = it.value * many, cash = it.cash * many) },
    )

    /** A clock stopped at a [local] time in a [zone]. */
    fun clock(local: String, zone: String = "UTC") = FixedTimeProvider(LocalDateTime.parse(local), ZoneId.of(zone))

    /** The days [from] one [to] another as the period picker gives them in UTC, null for one not picked. */
    fun period(from: String?, to: String?) = TimePeriod(
        fromToRange = FromToTimeRange(
            from = from?.let { Instant.parse("${it}T00:00:00Z") },
            to = to?.let { with(Utc) { LocalDate.parse(it).atTime(LocalTime.MAX).toUTC() } },
        )
    )
}
