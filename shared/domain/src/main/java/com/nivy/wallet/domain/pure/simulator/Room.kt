package com.nivy.wallet.domain.pure.simulator

import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * The savings' runs around a one-off expense's month, a run by index in each: each run's lowest
 * month's end [before] that month, none in the first, and its lowest [after], from that month on.
 * Compared by content.
 */
class RunLows(val before: DoubleArray, val after: DoubleArray) {
    override fun equals(other: Any?): Boolean =
        other is RunLows && before.contentEquals(other.before) && after.contentEquals(other.after)

    override fun hashCode(): Int = HashFactor * before.contentHashCode() + after.contentHashCode()

    override fun toString(): String = "RunLows(before=${before.contentToString()}, after=${after.contentToString()})"
}

/** The lows of [runs], each a month's end a month, around the month at index [month]. */
internal fun runLows(runs: List<DoubleArray>, month: Int): RunLows = RunLows(
    before = DoubleArray(runs.size) { run ->
        (0 until month).minOfOrNull { runs[run][it] } ?: Double.POSITIVE_INFINITY
    },
    after = DoubleArray(runs.size) { run -> (month until runs[run].size).minOf { runs[run][it] } },
)

/**
 * How many of the savings' runs go under a floor if an expense cost another value: its price, or
 * what it costs each time. Each run has its [rooms], the largest value at which it stays at the
 * floor or over at every month's end, less than anything when it's under whatever the value.
 * Strictly under: a run at the floor isn't. Worked out once for the floor, so that each value tried
 * is a binary search. The value is [least] at the least: nothing, or a loan's down payment.
 */
class UnderFloor(rooms: DoubleArray, val least: Double = 0.0) {
    /**
     * A one-off expense, [paid] now, in the runs [lows] are of. A run goes under when it was under
     * the [floor] before the expense's month, whatever the price, or when its lowest from then on,
     * the expense's [paid] added back and the price taken off, is under the floor.
     */
    constructor(lows: RunLows, floor: Double, paid: Double) : this(
        DoubleArray(lows.before.size) { run ->
            if (lows.before[run] < floor) Double.NEGATIVE_INFINITY else lows.after[run] + paid - floor
        },
    )

    // The rooms, least first.
    private val room = rooms.sortedArray()

    /** The runs there are. */
    val runs: Int get() = room.size

    /** The value past which every run goes under: [least] when every run does at any value. */
    val allUnderPast: Double get() = underPast(share = 1.0)

    /** The value past which [share] of the runs go under, [least] at the least. */
    fun underPast(share: Double): Double {
        if (room.isEmpty()) return least
        val under = ceil(share * room.size - Tiny).toInt().coerceIn(1, room.size)
        return room[under - 1].coerceAtLeast(least)
    }

    /** The runs that go under at [value]: those with less room than it. */
    fun count(value: Double): Int {
        var low = 0
        var high = room.size
        while (low < high) {
            val middle = (low + high) / 2
            if (room[middle] < value) low = middle + 1 else high = middle
        }
        return low
    }

    /**
     * The largest value at which at most [share] of the runs go under, less than all of them,
     * rounded down ([roundDownPrice]) but no less than [least]; null when more go under even at
     * [least].
     */
    fun largest(share: Double): Double? {
        val most = floor(share * room.size).toInt()
        val value = room.getOrNull(most) ?: return null
        return if (value >= least) roundDownPrice(value).coerceAtLeast(least) else null
    }
}

/**
 * How many times [whatIf]'s value has come out by each of [months]' ends: a one-off's price once,
 * from its month; a repeating amount each time it falls; a loan's payment each month it's paid, the
 * price setting the payment. Null for money in, or a value that comes out by none of them.
 */
fun timesBy(whatIf: WhatIf, months: List<YearMonth>): IntArray? {
    val falls: (YearMonth) -> Boolean = when (whatIf) {
        is WhatIf.Once -> { month -> !whatIf.income && month == whatIf.month }
        is WhatIf.Repeating -> whatIf.copy(amount = 1.0).let { each -> { month -> each.spentIn(month) > 0 } }
        is WhatIf.Financed -> { month ->
            whatIf.start.until(month, ChronoUnit.MONTHS) in 1..whatIf.financing.payments
        }
    }
    var times = 0
    val by = IntArray(months.size) { index ->
        if (falls(months[index])) times++
        times
    }
    return by.takeIf { times > 0 }
}

/**
 * How many of [runs], the savings' month's ends over [months], go under [floor] if [whatIf], an
 * expense, cost another value, everything else as it is: a one-off's price, a repeating amount each
 * time, or what's bought with a loan, the loan's other terms kept. Null for money in, or a value that
 * moves none of their ends.
 */
fun underFloor(whatIf: WhatIf, months: List<YearMonth>, runs: List<DoubleArray>, floor: Double): UnderFloor? {
    val times = timesBy(whatIf, months) ?: return null
    return when (whatIf) {
        is WhatIf.Once -> UnderFloor(runLows(runs, times.indexOfFirst { it > 0 }), floor, whatIf.amount)
        is WhatIf.Repeating -> UnderFloor(
            DoubleArray(runs.size) { eachTimeRoom(runs[it], times, whatIf.amount, floor) },
        )
        is WhatIf.Financed -> UnderFloor(
            DoubleArray(runs.size) { loanRoom(runs[it], times, whatIf.financing, floor) },
            least = whatIf.financing.downPayment,
        )
    }
}

/**
 * The room in a run, its month's [ends], for an amount that has come out [times] by each end and
 * is [amount] now: the most it can be each time with every end at [floor] or over. Each time takes
 * it from every end after, so an end with the amount put back and the floor taken off is shared
 * between the times it came out by then, and the least of those is the room. Less than anything
 * when an end before it first comes out is under the floor.
 */
internal fun eachTimeRoom(ends: DoubleArray, times: IntArray, amount: Double, floor: Double): Double =
    ends.indices.minOf { month ->
        val fallen = times[month]
        when {
            fallen > 0 -> (ends[month] + amount * fallen - floor) / fallen
            ends[month] < floor -> Double.NEGATIVE_INFINITY
            else -> Double.POSITIVE_INFINITY
        }
    }

/**
 * The room in a run, its month's [ends], for the price of what's bought with [financing], its
 * payments made [times] by each end: the largest price whose monthly payment fits the room for each
 * payment ([eachTimeRoom]). The down payment and the costs at the start are the same at any price.
 * Less than anything when no price does, even the down payment's.
 */
internal fun loanRoom(ends: DoubleArray, times: IntArray, financing: Financing, floor: Double): Double =
    financing.largestPriceFor(eachTimeRoom(ends, times, financing.monthly, floor)) ?: Double.NEGATIVE_INFINITY

/** [price] rounded down to half a tenth of its power of ten: 8,472 to 8,450, 472 to 470. */
internal fun roundDownPrice(price: Double): Double {
    if (price <= 0) return 0.0
    val step = Ten.pow(floor(log10(price))) / Twentieths
    return floor(price / step) * step
}

private const val HashFactor = 31
private const val Ten = 10.0
private const val Twentieths = 20

// Far finer than any share of 2,000 runs: 99% of them is the 1,980th, not the 1,981st.
private const val Tiny = 1e-9
