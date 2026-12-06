package com.nivy.budgets.range

// The buckets built up over a range, part after part up to the running one: what the period's
// "Buckets so far" shows, worked out apart from how it's drawn.

/**
 * What the buckets hold at a started part's end, from the range's first part on: what was [invested]
 * and [setAside], and of the spending money what's [notSpent], each part's left added up: below zero
 * once the parts went over by more than the others kept.
 */
internal data class SoFarBar(val invested: Double, val setAside: Double, val notSpent: Double)

/**
 * The buckets so far: a bar a part, none for a part still to come; what was [invested], and what
 * that comes to [investedAMonth] over the started parts' months, and [setAside], up to the last
 * started part. What isn't spent is what the parts over [carried] and what the running one has
 * [leftNow], when one is running.
 */
internal data class SoFar(
    val bars: List<SoFarBar?>,
    val invested: Double,
    val investedAMonth: Double?,
    val setAside: Double,
    val carried: Double,
    val leftNow: Double?,
) {
    /** All the buckets hold: what's invested, what's set aside and what isn't spent. */
    val total: Double get() = invested + setAside + carried + (leftNow ?: 0.0)
}

/** Null until the range's first part starts. */
internal fun soFar(range: BudgetRange): SoFar? {
    val started = range.parts.filter { it.started }
    if (started.isEmpty()) return null
    val bars = started.runningFold(SoFarBar(0.0, 0.0, 0.0)) { sum, part ->
        SoFarBar(sum.invested + part.investments, sum.setAside + part.setAside, sum.notSpent + part.left)
    }.drop(1)
    val last = bars.last()
    return SoFar(
        // The parts still to come, after those started, keep their places.
        bars = bars + List(range.parts.size - bars.size) { null },
        invested = last.invested,
        investedAMonth = aMonth(last.invested, started.sumOf { it.months }),
        setAside = last.setAside,
        carried = started.filter { it.over }.sumOf { it.left },
        leftNow = started.firstOrNull { !it.over }?.left,
    )
}
