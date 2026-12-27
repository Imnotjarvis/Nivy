package com.nivy.reports.trends

import androidx.compose.runtime.Immutable
import com.nivy.data.model.Category
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.domain.pure.forecast.Curve
import com.nivy.wallet.domain.pure.forecast.KnownAhead
import com.nivy.wallet.domain.pure.forecast.Shift
import com.nivy.wallet.domain.pure.forecast.amountLine
import com.nivy.wallet.domain.pure.forecast.bandsByStep
import com.nivy.wallet.domain.pure.forecast.capped
import com.nivy.wallet.domain.pure.forecast.curve
import com.nivy.wallet.domain.pure.forecast.endsAt
import com.nivy.wallet.domain.pure.forecast.lowsAt
import com.nivy.wallet.domain.pure.forecast.reach
import com.nivy.wallet.domain.pure.forecast.shift
import com.nivy.wallet.domain.pure.forecast.simulateCloses
import com.nivy.wallet.domain.pure.spending.Flow
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.YearMonth
import java.util.Objects
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.random.Random

/**
 * The net worth ahead, simulated from how it moved in the last 12 complete months: each month's
 * band, when the next round amount is likely reached, and how the runs spread each month. The
 * [spread] is empty when the runs all end alike.
 */
@Immutable
data class NetWorthOutlook(
    val months: ImmutableList<Band>,
    val milestone: LikelyMilestone?,
    val spread: ImmutableList<MonthSpread> = persistentListOf(),
)

/**
 * How a month ahead's runs end: their [ends], lowest first, and how thickly they fall along the line
 * all the months share ([together]) and along this month's own ([alone]). The [lows], lowest first,
 * are the lowest each run ends a month at up to this one. Equal to another of the same ends, lows
 * and curves.
 */
@Immutable
class MonthSpread(val ends: DoubleArray, val together: Curve, val alone: Curve, val lows: DoubleArray) {
    override fun equals(other: Any?): Boolean =
        other is MonthSpread && ends.contentEquals(other.ends) && together == other.together &&
            alone == other.alone && lows.contentEquals(other.lows)

    override fun hashCode(): Int = Objects.hash(ends.contentHashCode(), together, alone, lows.contentHashCode())
}

/**
 * A round net worth ahead: the month it's [likely] reached by, and the [early] and [late] months
 * that 8 runs in 10 reach it between; [late] is null when more than 1 run in 10 takes over
 * [MilestoneHorizon] months.
 */
@Immutable
data class LikelyMilestone(val amount: Double, val likely: YearMonth, val early: YearMonth, val late: YearMonth?)

/** A category's spending over the range's full months, and how it shifted. */
@Immutable
data class HabitShift(
    val category: Category?,
    val values: ImmutableList<Double>,
    val periods: ImmutableList<TimePeriod>,
    val shift: Shift,
)

/**
 * The net worth's outlook from [start], now, in the month [now]: the rest of this month moves as
 * what the past months' [rests] still moved from the same point in them to their end, then the
 * months ahead move as their [changes], oldest first, did, the last ones' more often, a month far
 * from the rest ([capped]) as the edge of the usual. What's [known] already, as a card's purchases
 * are until the card charges them, counts in the month it's dated in. The milestone's runs count it
 * too. Null with less than [MinOutlookMonths] of them.
 */
internal fun netWorthOutlook(
    start: Double,
    changes: List<Double>,
    rests: List<Double>,
    now: YearMonth,
    random: Random,
    known: KnownAhead = KnownAhead.None,
): NetWorthOutlook? {
    if (changes.size < MinOutlookMonths) return null
    // A one-off month, a car sold or a big purchase, doesn't steer the months ahead.
    val usual = capped(changes)
    val usualRests = capped(rests)
    // One set of runs for the bands and the spread, drawn before the milestone's, as ever: the
    // months after this one's end.
    val runs = simulateCloses(start, usualRests, usual, ForecastMonths, random, known = known)
        .map { it.copyOfRange(1, it.size) }
    val bands = bandsByStep(runs)
    // The milestone's runs hold this month's end too: a round amount can be reached in it.
    val milestone = nextRound(start)?.let { amount ->
        val reaching = simulateCloses(start, usualRests, usual, MilestoneHorizon, random, known = known)
        reach(reaching, amount)?.let { reached ->
            LikelyMilestone(
                amount = amount,
                likely = now.plusMonths(reached.likely - 1L),
                early = now.plusMonths(reached.early - 1L),
                late = reached.late?.let { now.plusMonths(it - 1L) },
            )
        }
    }
    return NetWorthOutlook(bands.toImmutableList(), milestone, spread(runs).toImmutableList())
}

// Each month's spread of [runs], or none when they all end alike.
private fun spread(runs: List<DoubleArray>): List<MonthSpread> {
    val steps = runs.firstOrNull()?.size ?: 0
    val ends = (0 until steps).map { endsAt(runs, it) }
    val shared = amountLine(ends) ?: return emptyList()
    val months = ends.mapIndexedNotNull { step, month ->
        val together = curve(month, shared)
        val alone = amountLine(listOf(month))?.let { curve(month, it) }
        if (together != null && alone != null) MonthSpread(month, together, alone, lowsAt(runs, step)) else null
    }
    return months.takeIf { it.size == ends.size }.orEmpty()
}

/**
 * How the categories' spending shifted over the full ones of [months], their [spans] alike: those
 * that moved by [atLeast] a month and a fifth or more, the biggest moves first.
 */
internal fun habitShifts(
    months: List<MonthTrend>,
    spans: List<MonthSpan>,
    flows: List<Flow>,
    atLeast: Double,
): List<HabitShift> {
    val full = spans.zip(months).filter { (_, month) -> month.full }.map { it.first }
    val expenses = flows.filter { !it.income }
    return expenses.map { it.category }.distinct().mapNotNull { category ->
        val values = full.map { span ->
            val days = span.days.toSet()
            expenses.filter { it.category == category && it.day in days }.sumOf { it.amount }
        }
        shift(values, atLeast)?.let { shift ->
            HabitShift(category, values.toImmutableList(), full.map { it.period }.toImmutableList(), shift)
        }
    }.sortedByDescending { abs(it.shift.after - it.shift.before) }.take(ListedShifts)
}

// The next round amount above [netWorth]: a step of half its power of ten, 15,000 above 12,147.
private fun nextRound(netWorth: Double): Double? {
    if (netWorth < 1) return null
    val step = 10.0.pow(floor(log10(netWorth))) / 2
    return (floor(netWorth / step) + 1) * step
}

private const val MinOutlookMonths = 3

/** The complete months whose net worth changes the outlook draws on. */
internal const val OutlookMonths = 12

/** The months after this one that the milestone's runs reach. */
internal const val MilestoneHorizon = 36
private const val ListedShifts = 3
