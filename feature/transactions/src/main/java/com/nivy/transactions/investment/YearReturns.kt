package com.nivy.transactions.investment

import androidx.compose.runtime.Immutable
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.localDate
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.time.LocalDate
import java.time.Month

/**
 * What the money invested gained in a year, from [first] to [last]: more than one where no update came near the end of
 * the [missing] ones to tell them apart.
 *
 * @property running whether it's this year, or ends with it: up to the last update.
 * @property upTo the day of the last update, in a year that's finished where none came near its end; null otherwise.
 * @property gained how much more the gain on the money put in was at its end than at its start; less, below zero.
 * @property returned what the money invested returned, 0.1 for 10%, by how long each part of it was in; null when
 * nothing was. It's [yearly] in years together that come to one or more, and otherwise of the whole time.
 */
@Immutable
data class YearReturn(
    val first: Int,
    val last: Int,
    val missing: ImmutableList<Int>,
    val running: Boolean,
    val upTo: LocalDate?,
    val gained: Double,
    val returned: Double?,
    val yearly: Boolean,
)

/** Where a return's bar goes on the scale of them all, from 0 to 1: a gain's starts at zero, a loss's ends there. */
@Immutable
internal data class ReturnBar(val start: Float, val end: Float)

/**
 * The return by year of an account valued at least once, the latest first: calendar years, in the phone's time zone. A
 * year ends at the update nearest to its end, in its December or in the January after, and the next one starts there;
 * this year, at the last update. Two rows or more are worth a panel.
 */
internal fun ValueHistory.yearReturns(converter: TimeConverter): ImmutableList<YearReturn> {
    val last = standing(updates.lastIndex)
    val thisYear = now.localDate(converter).year
    val missing = mutableListOf<Int>()
    val rows = mutableListOf<YearReturn>()
    var from = opening(converter)
    for (year in from.time.localDate(converter).year..thisYear) {
        val nearItsEnd = if (year < thisYear) updateNearEndOf(year, converter)?.let(::standing) else last
        val to = nearItsEnd ?: last.takeIf { it.time.localDate(converter).year <= year }
        if (to == null) {
            // Later updates came, so it's told with the next year.
            missing += year
        } else if (from.time.localDate(converter) < to.time.localDate(converter)) {
            // One that ends on the day it starts has nothing to measure: the next starts there too.
            val returned = returnBetween(from, to, converter, overYears = missing.isNotEmpty())
            rows += YearReturn(
                first = missing.firstOrNull() ?: year,
                last = year,
                missing = missing.toImmutableList(),
                running = year == thisYear,
                upTo = if (nearItsEnd == null) to.time.localDate(converter) else null,
                gained = (to.gain - from.gain).toDouble(),
                returned = returned?.rate,
                yearly = returned?.yearly == true,
            )
            from = to
            missing.clear()
        }
        if (to?.step == last.step) break
    }
    return rows.asReversed().toImmutableList()
}

/** The bars of these returns, on one scale from the least to the most, with zero in it; null for one without. */
internal fun List<YearReturn>.bars(): List<ReturnBar?> {
    val returns = mapNotNull { it.returned }
    val least = minOf(0.0, returns.minOrNull() ?: 0.0)
    val most = maxOf(0.0, returns.maxOrNull() ?: 0.0)
    fun place(returned: Double): Float = if (least < most) ((returned - least) / (most - least)).toFloat() else 0f
    return map { year ->
        year.returned?.let { ReturnBar(start = place(minOf(0.0, it)), end = place(maxOf(0.0, it))) }
    }
}

// The update nearest to the midnight that ends a [year], of those in the 31 days on either side of it; of two at one
// time, the last.
private fun ValueHistory.updateNearEndOf(year: Int, converter: TimeConverter): Int? {
    val nextYear = LocalDate.of(year + 1, Month.JANUARY, 1)
    val end = with(converter) { nextYear.atStartOfDay().toUTC() }
    val from = with(converter) { nextYear.minusMonths(1).atStartOfDay().toUTC() }
    val until = with(converter) { nextYear.plusMonths(1).atStartOfDay().toUTC() }
    val near = updates.filter { it.time >= from && it.time < until }
    val nearest = near.minByOrNull { minOf(it.time, end).secondsTo(maxOf(it.time, end)) } ?: return null
    return updates.indexOfLast { it.time == nearest.time }
}
