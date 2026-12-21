package com.nivy.simulator.insights

import androidx.compose.runtime.Immutable
import com.nivy.base.kotlinxserilzation.KSerializerYearMonth
import com.nivy.simulator.Projection
import com.nivy.simulator.RoomScale
import com.nivy.simulator.SimulatorRange
import com.nivy.simulator.largestWithinLimit
import com.nivy.simulator.project
import com.nivy.simulator.roomScale
import com.nivy.simulator.runsOut
import com.nivy.simulator.usecase.MonthsAhead
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.domain.pure.simulator.SimulatedMonth
import com.nivy.wallet.domain.pure.simulator.UsualMonth
import com.nivy.wallet.domain.pure.simulator.WhatIf
import com.nivy.wallet.domain.pure.simulator.underFloor
import kotlinx.serialization.Serializable
import java.time.YearMonth
import kotlin.math.abs
import kotlin.random.Random

// What each panel What if lends an answer shows: all it draws, as the answer keeps it, worked out over
// the year ahead by the simulator's own projection.

/**
 * The savings at the end of each month of a year, from [first] on, [with] a [change] in every month's
 * spending, above zero for more and below for less, and [without] it. With it they're likely lowest in
 * [lowestIn], and as low as [low] in a busier month, most months [spending] that much; they set off from
 * [start], and are back there in [backBy], when they are.
 */
@Serializable
@Immutable
internal data class WhatIfSavingsShown(
    val currency: String,
    val change: Double,
    @Serializable(with = KSerializerYearMonth::class) val first: YearMonth,
    val with: List<Band>,
    val without: List<Double>,
    @Serializable(with = KSerializerYearMonth::class) val lowestIn: YearMonth,
    val low: Double,
    val spending: Double,
    val start: Double,
    @Serializable(with = KSerializerYearMonth::class) val backBy: YearMonth? = null,
)

/**
 * How much of the money in goes out in each of a year's [months], as they usually go and with a [change]
 * in their spending, above zero for more and below for less. Most months it's [share] of it, against
 * [shareBefore] without the change. Such a month saves [saved], or takes that from the savings when it's
 * below zero; they run out in [runsOut], when they do.
 */
@Serializable
@Immutable
internal data class PressureShown(
    val currency: String,
    val change: Double,
    val months: List<MonthShown>,
    val share: Double,
    val shareBefore: Double,
    val saved: Double,
    @Serializable(with = KSerializerYearMonth::class) val runsOut: YearMonth? = null,
) {
    /** The [months], each with the [change] in its spending, for the simulator's bars to draw. */
    val simulated: List<SimulatedMonth>
        get() = months.map {
            SimulatedMonth(
                usual = UsualMonth(
                    month = it.month,
                    income = it.moneyIn,
                    plannedIncome = 0.0,
                    planned = it.spending,
                    everyday = 0.0,
                ),
                spent = change,
                received = 0.0,
            )
        }
}

/** A [month] as it usually goes: its [moneyIn], and its [spending]. */
@Serializable
@Immutable
internal data class MonthShown(
    @Serializable(with = KSerializerYearMonth::class) val month: YearMonth,
    val moneyIn: Double,
    val spending: Double,
)

/**
 * The risk of the savings dipping below the [floor] within a year, at each price a purchase in [month], its
 * first, may have: [under] is how many of the [runs] simulated do at each stop of the chart's [scale]. The
 * [largest] price keeps it to 10%, null when none does. The price [asked] about is marked, when there's one.
 */
@Serializable
@Immutable
internal data class RoomShown(
    val currency: String,
    @Serializable(with = KSerializerYearMonth::class) val month: YearMonth,
    val floor: Double,
    val scale: RoomScale,
    val under: List<Int>,
    val runs: Int,
    val largest: Double? = null,
    val asked: PriceShown? = null,
)

/** A [price], and how many of the runs go [under] the floor at it. */
@Serializable
@Immutable
internal data class PriceShown(val price: Double, val under: Int)

/**
 * The savings over the year [ahead] with a [change] in each month's spending, drawn with [random]; null
 * without one to try, as [changed] has it.
 */
internal fun whatIfSavingsShown(
    ahead: MonthsAhead,
    change: Double?,
    currency: String,
    random: Random,
): WhatIfSavingsShown? = changed(ahead, change, random)?.let { projection ->
    val savings = projection.savings
    val most = projection.most.month
    WhatIfSavingsShown(
        currency = currency,
        change = most.spent,
        first = ahead.first,
        with = savings.with,
        without = savings.without,
        lowestIn = savings.lowest.month,
        low = savings.lowest.low,
        spending = most.usual.spending + most.spent,
        start = ahead.start,
        backBy = savings.backBy,
    )
}

/**
 * How much of the money in goes out over the year [ahead] with a [change] in each month's spending, the
 * savings drawn with [random]; null without one to try, as [changed] has it, or when most months bring no
 * money in, with nothing for the spending to be a share of.
 */
internal fun pressureShown(ahead: MonthsAhead, change: Double?, currency: String, random: Random): PressureShown? {
    if (!ahead.bringsMoneyIn) return null
    return changed(ahead, change, random)?.let { projection ->
        val most = projection.most.month
        PressureShown(
            currency = currency,
            change = most.spent,
            months = projection.months.map { MonthShown(it.month, it.usual.moneyIn, it.usual.spending) },
            share = most.share,
            shareBefore = projection.most.shareBefore,
            saved = most.change,
            // Said only of months that take from the savings.
            runsOut = projection.runsOut.takeIf { most.change < 0 },
        )
    }
}

/**
 * The risk of the savings dipping below [floor], zero without one, within the year [ahead], at each price
 * of one purchase in its first month, the runs drawn with [random]: at the [price] asked about too, when
 * there's one. Null for a floor below zero, or a price that isn't above it.
 */
internal fun roomShown(
    ahead: MonthsAhead,
    price: Double?,
    floor: Double?,
    currency: String,
    random: Random,
): RoomShown? {
    if (price != null && !(price > 0 && price < MostTried)) return null
    if (floor != null && !(floor >= 0 && floor < MostTried)) return null
    val keep = floor ?: 0.0
    val purchase = WhatIf.Once(price ?: 0.0, ahead.first)
    val projection = project(ahead, listOf(purchase), SimulatorRange.OneYear, random)
    val under = projection?.savings?.runs?.let { runs ->
        underFloor(purchase, projection.months.map { it.month }, runs.ends, keep)
    } ?: return null
    val largest = under.largestWithinLimit
    // Without a price, the axis goes as far as for one of a usual month's money, or further: where every run
    // goes under whatever the price, the line has no climb for the axis to end past.
    val scale = roomScale(under, own = price ?: projection.most.month.usual.money, largest = largest)
    return RoomShown(
        currency = currency,
        month = ahead.first,
        floor = keep,
        scale = scale,
        under = scale.values.map(under::count),
        runs = under.runs,
        largest = largest,
        asked = price?.let { PriceShown(it, under.count(it)) },
    )
}

/** Whether money comes in in most months of the year ahead, for the spending to be a share of it. */
internal val MonthsAhead.bringsMoneyIn: Boolean
    get() = year.let { months -> months.count { it.moneyIn > 0 } * 2 > months.size }

/**
 * The year [ahead] with a [change] in each month's spending from its first on, drawn with [random]. Null
 * without a change, or for none, and for one that takes more off than some month spends: spending never
 * goes below zero.
 */
private fun changed(ahead: MonthsAhead, change: Double?, random: Random): Projection? {
    val tried = change?.takeIf { it != 0.0 && abs(it) < MostTried } ?: return null
    if (ahead.year.any { it.spending + tried < 0 }) return null
    val plan = listOf(WhatIf.Repeating(tried, months = 1, from = ahead.first))
    return project(ahead, plan, SimulatorRange.OneYear, random)
}

// The year's months: none with too little of the past.
private val MonthsAhead.year: List<UsualMonth> get() = months.orEmpty().take(SimulatorRange.OneYear.months)

// The most a month moves: its money in, or its spending when that's more.
private val UsualMonth.money: Double get() = maxOf(moneyIn, spending)

// No amount to try is as large as this, a million billions: a chart has no round steps for what comes near
// the largest a number can be.
private const val MostTried = 1e15
