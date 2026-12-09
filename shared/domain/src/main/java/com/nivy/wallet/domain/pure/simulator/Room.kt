package com.nivy.wallet.domain.pure.simulator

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
 * How many of the runs in [lows] go under [floor] if a one-off expense, [paid] now, cost another
 * price. A run goes under when it was under the floor before the expense's month, whatever the
 * price, or when its lowest from then on, the expense's [paid] added back and the price taken off,
 * is under the floor. Strictly under: a run at the floor isn't. Worked out once for the floor, so
 * that each price tried is a binary search.
 */
class UnderFloor(lows: RunLows, floor: Double, paid: Double) {
    // What each run can pay and stay at the floor or over, least first; less than nothing for a run
    // under it before the expense.
    private val room = DoubleArray(lows.before.size) { run ->
        if (lows.before[run] < floor) Double.NEGATIVE_INFINITY else lows.after[run] + paid - floor
    }.apply { sort() }

    /** The runs there are. */
    val runs: Int get() = room.size

    /** The price past which every run goes under: nothing when every run does at any price. */
    val allUnderPast: Double get() = room.lastOrNull()?.coerceAtLeast(0.0) ?: 0.0

    /** The runs that go under at [price]: those with less room than it. */
    fun count(price: Double): Int {
        var low = 0
        var high = room.size
        while (low < high) {
            val middle = (low + high) / 2
            if (room[middle] < price) low = middle + 1 else high = middle
        }
        return low
    }

    /**
     * The largest price at which at most [share] of the runs go under, less than all of them,
     * rounded down ([roundDownPrice]); null when more go under even at a price of nothing.
     */
    fun largestPrice(share: Double): Double? {
        val most = floor(share * room.size).toInt()
        val price = room.getOrNull(most) ?: return null
        return if (price >= 0) roundDownPrice(price) else null
    }
}

/** [price] rounded down to half a tenth of its power of ten: 8,472 to 8,450, 472 to 470. */
internal fun roundDownPrice(price: Double): Double {
    if (price <= 0) return 0.0
    val step = Ten.pow(floor(log10(price))) / Twentieths
    return floor(price / step) * step
}

private const val HashFactor = 31
private const val Ten = 10.0
private const val Twentieths = 20
