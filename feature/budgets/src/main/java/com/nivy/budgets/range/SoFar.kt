package com.nivy.budgets.range

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

// The buckets built up over a range, part after part up to the running one: what the period's
// "Buckets so far" shows, worked out apart from how it's drawn. An answer keeps it as it is.

/**
 * What the buckets hold at a started month's end, from the range's first month on: what was
 * [invested] and [setAside], and of the spending money what's [notSpent], the left of each month the
 * range doesn't cut added up: below zero once the months went over by more than the others kept.
 */
@Serializable
@Immutable
internal data class SoFarBar(val invested: Double, val setAside: Double, val notSpent: Double) {
    /** What was [invested] alone. */
    fun investedOnly(): SoFarBar = SoFarBar(invested, setAside = 0.0, notSpent = 0.0)
}

/**
 * The buckets so far, worked out a month at a time whatever the range's parts: a bar a part, the
 * buckets at the end of its last started month, none for a part still to come; what was [invested],
 * and what that comes to [investedAMonth] over the started months, and [setAside], up to the last
 * started month, the months the range cuts too. What isn't spent counts the months the range doesn't
 * cut: what the finished ones [carried], and what the running month has [leftNow], when one is
 * running and the range doesn't cut it; [notSpent] is the two together, as the last bar has it. While
 * the running month [awaitsIncome], it has nothing left to count, nor is it over.
 */
@Serializable
@Immutable
internal data class SoFar(
    val bars: List<SoFarBar?>,
    val invested: Double,
    val investedAMonth: Double?,
    val setAside: Double,
    val carried: Double,
    val leftNow: Double?,
    val awaitsIncome: Boolean = false,
) {
    /** All that isn't spent so far, the running month's too: below zero once more went over than was kept. */
    val notSpent: Double get() = carried + (leftNow ?: 0.0)

    /** All the buckets hold: what's invested, what's set aside and what isn't spent. */
    val total: Double get() = invested + setAside + notSpent
}

/** Null until the range's first month starts. */
internal fun soFar(range: BudgetRange): SoFar? {
    val started = range.months.filter { it.started }
    if (started.isEmpty()) return null
    // A slice of a month says nothing of what it didn't spend: what it invested and set aside counts.
    val totals = started.runningFold(SoFarBar(0.0, 0.0, 0.0)) { sum, month ->
        val notSpent = if (month.cut) 0.0 else month.left
        SoFarBar(sum.invested + month.investments, sum.setAside + month.setAside, sum.notSpent + notSpent)
    }.drop(1)
    val last = totals.last()
    return SoFar(
        // The parts still to come, after those started, keep their places.
        bars = range.parts.map { part ->
            totals.getOrNull(started.indexOfLast { it.first in part.first..part.last })
        },
        invested = last.invested,
        investedAMonth = aMonth(last.invested, started.sumOf { it.months }),
        setAside = last.setAside,
        carried = started.filter { it.whole }.sumOf { it.left },
        leftNow = started.firstOrNull { it.running && !it.cut && !it.awaitsIncome }?.left,
        awaitsIncome = range.awaitsIncome,
    )
}
