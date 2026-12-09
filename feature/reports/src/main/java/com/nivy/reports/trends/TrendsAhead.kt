package com.nivy.reports.trends

import com.nivy.wallet.domain.pure.forecast.AmountLine
import com.nivy.wallet.domain.pure.forecast.SpreadPoints
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

// The months ahead's figures and the ridges' geometry, apart from drawing them.

/**
 * The target the months ahead start with: the nearest month's [nearestMiddle], to a twentieth of its
 * power of ten. 14,703 is 14,500.
 */
internal fun defaultTarget(nearestMiddle: Double): Double {
    val step = power(nearestMiddle) / DefaultSteps
    return (nearestMiddle / step).roundToInt() * step
}

/**
 * The target dragged to [amount]: to a hundredth of [nearestMiddle]'s power of ten, 100 for 14,703,
 * and kept inside the [line] the month is drawn along.
 */
internal fun snappedTarget(amount: Double, nearestMiddle: Double, line: AmountLine): Double {
    val step = power(nearestMiddle) / DragSteps
    val lowest = ceil(line.lo / step) * step
    val highest = floor(line.hi / step) * step
    val snapped = (amount / step).roundToInt() * step
    return if (lowest <= highest) snapped.coerceIn(lowest, highest) else snapped
}

/** How many outcomes of 100 the [below] of [runs] make, rounded. */
internal fun outOf100(below: Int, runs: Int): Int = if (runs > 0) (Hundred * below / runs).roundToInt() else 0

/**
 * Round amounts across the [line], about [count] of them, as an axis has them: 1, 2, 2.5 or 5 apart,
 * times a power of ten.
 */
internal fun amountTicks(line: AmountLine, count: Int): List<Double> {
    val raw = (line.hi - line.lo) / count
    if (raw <= 0) return emptyList()
    val power = 10.0.pow(floor(log10(raw)))
    val step = TickSteps.map { it * power }.first { it >= raw }
    val first = ceil(line.lo / step)
    return generateSequence(first) { it + 1 }.map { it * step }.takeWhile { it <= line.hi }.toList()
}

// The power of ten of [amount]'s size, 10,000 for 14,703; 1 under 1.
private fun power(amount: Double): Double = 10.0.pow(floor(log10(abs(amount).coerceAtLeast(1.0))))

/**
 * Where the ridges are drawn on a canvas [width] by [height], in px: a month a ridge, the nearest at
 * the front, each one further on [stepX] right and [stepY] up from the one before. Each stands on
 * its floor, the front one's [floorInset] over the canvas's bottom, from [nameRoom] in, where the
 * month's name is, across what the months leave, and is [tall] where the highest of the [curves],
 * each along the [line], peaks.
 */
internal class RidgeLayout(
    val width: Float,
    val height: Float,
    val nameRoom: Float,
    val stepX: Float,
    val stepY: Float,
    val tall: Float,
    val floorInset: Float,
    val line: AmountLine,
    val curves: List<DoubleArray>,
) {
    private val peak = curves.maxOfOrNull { it.maxOrNull() ?: 0.0 }?.takeIf { it > 0 } ?: 1.0

    /** How wide each floor is. */
    val span: Float = width - nameRoom - stepX * (curves.size - 1).coerceAtLeast(0)

    /** The floor of the [month], counted from 0 at the front. */
    fun base(month: Int): Float = height - floorInset - month * stepY

    /** Where [amount] is across the [month]'s floor. */
    fun x(amount: Double, month: Int): Float =
        nameRoom + month * stepX + ((amount - line.lo) / (line.hi - line.lo)).toFloat() * span

    /** The x of the [month]'s point [index] along the line. */
    fun pointX(month: Int, index: Int): Float = x(line.amount(index), month)

    /** The y of the [month]'s ridge at its point [index]. */
    fun pointY(month: Int, index: Int): Float = base(month) - (curves[month][index] / peak).toFloat() * tall

    /** How tall the [month]'s ridge is at [x], between its points. */
    fun heightAt(month: Int, x: Float): Float {
        val along = (x - nameRoom - month * stepX) / span * (SpreadPoints - 1)
        if (along < 0 || along > SpreadPoints - 1) return 0f
        val below = floor(along).toInt().coerceAtMost(SpreadPoints - 2)
        val share = along - below
        val curve = curves[month]
        val value = curve[below] + (curve[below + 1] - curve[below]) * share
        return (value / peak).toFloat() * tall
    }

    /** Whether ([x], [y]) is inside the [month]'s ridge, between its floor and its top. */
    fun inBody(month: Int, x: Float, y: Float): Boolean {
        val base = base(month)
        val height = heightAt(month, x)
        return height > 0 && y <= base && y >= base - height
    }

    /**
     * The month a tap at ([x], [y]) picks: the frontmost whose ridge holds it; else the one whose
     * floor's strip, from its floor up to the next one's, it's in. Above them all, the furthest;
     * under them all, the nearest.
     */
    fun pick(x: Float, y: Float): Int {
        curves.indices.firstOrNull { inBody(it, x, y) }?.let { return it }
        val strip = floor((height - floorInset - y) / stepY).toInt()
        return strip.coerceIn(0, (curves.size - 1).coerceAtLeast(0))
    }
}

private const val DefaultSteps = 20
private const val DragSteps = 100
private const val Hundred = 100.0
private val TickSteps = listOf(1.0, 2.0, 2.5, 5.0, 10.0)
