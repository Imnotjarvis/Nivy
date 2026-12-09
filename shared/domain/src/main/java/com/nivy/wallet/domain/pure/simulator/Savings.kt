package com.nivy.wallet.domain.pure.simulator

import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.domain.pure.forecast.band
import com.nivy.wallet.domain.pure.forecast.bandsByStep
import com.nivy.wallet.domain.pure.forecast.simulateMonths
import com.nivy.wallet.domain.pure.spending.median
import java.time.YearMonth
import kotlin.random.Random

/**
 * The savings at the end of each month ahead: [with] a simulation, likely and in the band 8 runs
 * in 10 stay within, and [without] it, as the months usually go; the [lowest] month with it; and
 * [backBy], the first month after the lowest likely back to where they started, when the lowest is
 * below that and they're back within the months. [lows] are the runs' lows around a one-off
 * expense's month, when one was asked for.
 */
data class SavingsAhead(
    val with: List<Band>,
    val without: List<Double>,
    val lowest: LowestSavings,
    val backBy: YearMonth?,
    val lows: RunLows? = null,
)

/** The lowest savings ahead: in [month], [likely], and as low as [low] in busier months. */
data class LowestSavings(val month: YearMonth, val likely: Double, val low: Double)

/**
 * The savings from [start] through [months], each adding its change. Each month's everyday spending
 * also comes out more or less than [months] have it, by as much as one of the [past] months was
 * apart from their median month, drawn as the forecasts draw past months ([simulateMonths]), the
 * last months' more often. More or less alike, so that the likely savings stay where the months add
 * up to, and the band shows how far a busier or a quieter run takes them. With [expense], the index
 * of a one-off expense's month, the same runs' lows around it. Null without months.
 */
fun savingsAhead(
    start: Double,
    months: List<SimulatedMonth>,
    past: List<PastMonth>,
    random: Random,
    expense: Int? = null,
): SavingsAhead? {
    if (months.isEmpty()) return null
    val expected = months.runningFold(start) { savings, month -> savings + month.change }.drop(1)
    val without = months.runningFold(start) { savings, month -> savings + month.changeBefore }.drop(1)
    // Spending more takes from the savings and spending less adds to them: oldest first.
    val usual = median(past.map { it.everyday }) ?: 0.0
    val apart = past.sortedBy { it.month }.flatMap { listOf(usual - it.everyday, it.everyday - usual) }
    val runs = simulateMonths(0.0, apart, months.size, random)
        .map { noise -> DoubleArray(months.size) { expected[it] + noise[it] } }
    val bands = if (runs.isEmpty()) expected.map { Band(it, it, it) } else bandsByStep(runs)

    val at = bands.indices.minBy { bands[it].likely }
    val low = if (runs.isEmpty()) bands[at].low else band(DoubleArray(runs.size) { runs[it].min() }).low
    val lowest = LowestSavings(months[at].month, bands[at].likely, low)
    val backBy = (at + 1 until months.size)
        .firstOrNull { lowest.likely < start && bands[it].likely >= start }
        ?.let { months[it].month }
    // Without a past to vary them, the one run is the months as they add up.
    val lows = expense?.takeIf { it in months.indices }
        ?.let { runLows(runs.ifEmpty { listOf(expected.toDoubleArray()) }, it) }
    return SavingsAhead(with = bands, without = without, lowest = lowest, backBy = backBy, lows = lows)
}
