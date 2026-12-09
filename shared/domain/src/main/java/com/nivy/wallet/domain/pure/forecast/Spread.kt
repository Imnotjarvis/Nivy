package com.nivy.wallet.domain.pure.forecast

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** The points a curve has along its line. */
const val SpreadPoints = 180

/** The amounts from [lo] to [hi], [SpreadPoints] of them evenly apart, that a curve is drawn along. */
data class AmountLine(val lo: Double, val hi: Double) {
    /** The amount at the point [index], counted from 0 at [lo]. */
    fun amount(index: Int): Double = lo + (hi - lo) * index / (SpreadPoints - 1)
}

/**
 * How thickly a step's runs end along [line]: [heights], one a point, whose area over the line is 1.
 * Two curves of the same heights along the same line are equal.
 */
class Curve(val line: AmountLine, val heights: DoubleArray) {
    override fun equals(other: Any?): Boolean =
        other is Curve && line == other.line && heights.contentEquals(other.heights)

    override fun hashCode(): Int = HashBase * line.hashCode() + heights.contentHashCode()
}

/** The value each of [runs], which each hold a value a step, ends [step] at, lowest first. */
fun endsAt(runs: List<DoubleArray>, step: Int): DoubleArray = DoubleArray(runs.size) { runs[it][step] }.sortedArray()

/**
 * The lowest value each of [runs] has held from its first step up to and including [step], lowest
 * first: what [below] counts to tell the runs that went under an amount on the way, not only at the end.
 */
fun lowsAt(runs: List<DoubleArray>, step: Int): DoubleArray =
    DoubleArray(runs.size) { index -> (0..step).minOf { runs[index][it] } }.sortedArray()

/**
 * The line that the [steps], each its ends lowest first, are drawn along together: from the lowest
 * 0.3rd percentile to the highest 99.7th, and 4 in 100 of that more on each side. Null when they all
 * end alike, with no width to draw.
 */
fun amountLine(steps: List<DoubleArray>): AmountLine? {
    fun at(sorted: DoubleArray, share: Double) = sorted[((sorted.size - 1) * share).roundToInt()]
    val filled = steps.filter { it.isNotEmpty() }
    val lo = filled.minOfOrNull { at(it, LowEdge) }
    val hi = filled.maxOfOrNull { at(it, HighEdge) }
    if (lo == null || hi == null || hi <= lo) return null
    val room = (hi - lo) * Room
    return AmountLine(lo - room, hi + room)
}

/**
 * How thickly [sortedEnds] fall along [line]: a Gaussian kernel density estimate, the kernel half
 * as wide as the ends' deviation. The runs replay about ten past months, and a narrower kernel shows
 * those ten as separate humps. Null when the ends all fall alike, with no deviation to go by.
 */
fun curve(sortedEnds: DoubleArray, line: AmountLine): Curve? {
    val n = sortedEnds.size
    val mean = sortedEnds.average()
    val deviation = if (n > 1) sqrt(sortedEnds.sumOf { (it - mean) * (it - mean) } / (n - 1)) else 0.0
    val width = deviation * Smoothing
    if (width <= 0.0 || width.isNaN()) return null
    val scale = 1.0 / (n * width * sqrt(2 * PI))
    val heights = DoubleArray(SpreadPoints) { index ->
        val amount = line.amount(index)
        sortedEnds.sumOf { end ->
            val z = (amount - end) / width
            exp(-z * z / 2)
        } * scale
    }
    return Curve(line, heights)
}

/** How many of [sortedEnds], lowest first, are under [amount]: exactly, by a binary search. */
fun below(sortedEnds: DoubleArray, amount: Double): Int {
    var low = 0
    var high = sortedEnds.size
    while (low < high) {
        val middle = (low + high) ushr 1
        if (sortedEnds[middle] < amount) low = middle + 1 else high = middle
    }
    return low
}

// The line's edges: the 0.3rd and 99.7th percentiles, 4 in 100 of their distance more each side.
private const val LowEdge = 0.003
private const val HighEdge = 0.997
private const val Room = 0.04

// The kernel's width, in the ends' deviations.
private const val Smoothing = 0.5
private const val HashBase = 31
