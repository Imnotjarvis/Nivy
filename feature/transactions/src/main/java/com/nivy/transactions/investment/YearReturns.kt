package com.nivy.transactions.investment

import androidx.compose.runtime.Immutable
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.localDate
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.time.LocalDate
import java.time.Month
import kotlin.math.abs

/**
 * What the money invested gained in a year, from [first] to [last]: more than one where no update came near the end of
 * those before the last to tell them apart.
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
    val running: Boolean,
    val upTo: LocalDate?,
    val gained: Double,
    val returned: Double?,
    val yearly: Boolean,
)

/**
 * The return by year of an account valued at least once, the latest first: calendar years, in the phone's time zone. A
 * year ends at the update nearest to its end, in its December or in the January after, and the next one starts there;
 * this year, at the last update. Two rows or more are worth a panel.
 */
internal fun ValueHistory.yearReturns(converter: TimeConverter): ImmutableList<YearReturn> {
    val last = standing(updates.lastIndex)
    val thisYear = now.localDate(converter).year
    val rows = mutableListOf<YearReturn>()
    var from = opening(converter)
    var first = from.time.localDate(converter).year
    for (year in first..thisYear) {
        val nearItsEnd = if (year < thisYear) updateNearEndOf(year, converter)?.let(::standing) else last
        // Without one, and with later updates, it's told with the next year.
        val to = nearItsEnd ?: last.takeIf { it.time.localDate(converter).year <= year } ?: continue
        // One that ends on the day it starts has nothing to measure: the next starts there too.
        if (from.time.localDate(converter) < to.time.localDate(converter)) {
            val returned = returnBetween(from, to, converter, overYears = first < year)
            rows += YearReturn(
                first = first,
                last = year,
                running = year == thisYear,
                upTo = if (nearItsEnd == null) to.time.localDate(converter) else null,
                gained = (to.gain - from.gain).toDouble(),
                returned = returned?.rate,
                yearly = returned?.yearly == true,
            )
            from = to
        }
        first = year + 1
    }
    return rows.asReversed().toImmutableList()
}

// The update nearest to the midnight that ends a [year], of those in the 31 days on either side of it; of two at one
// time, the last.
private fun ValueHistory.updateNearEndOf(year: Int, converter: TimeConverter): Int? {
    val nextYear = LocalDate.of(year + 1, Month.JANUARY, 1)
    fun startOf(day: LocalDate) = with(converter) { day.atStartOfDay().toUTC() }
    return updates.indices.reversed()
        .filter { updates[it].time >= startOf(nextYear.minusMonths(1)) }
        .filter { updates[it].time < startOf(nextYear.plusMonths(1)) }
        .minByOrNull { abs(updates[it].time.secondsTo(startOf(nextYear))) }
}
