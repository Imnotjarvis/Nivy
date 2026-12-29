package com.nivy.transactions.investment

import com.nivy.base.time.TimeConverter
import com.nivy.base.time.localDate
import java.math.BigDecimal
import java.time.Instant
import kotlin.math.abs
import kotlin.math.pow

/**
 * What the money invested returned over all of a period, 0.1 for 10%: the one rate that takes the [opening] value,
 * and each of the [flows] into the investments, or out of them, for as long as it was in, to the [closing] value.
 * [to] is later than [from]. With several, it's the nearest to 0, on the side of what was gained; null when nothing
 * was invested, or when no rate does it. All of it lost is -1.
 */
internal fun periodReturn(opening: Double, flows: List<Move>, closing: Double, from: Instant, to: Instant): Double? {
    val length = from.secondsTo(to)
    val invested = opening + flows.sumOf { maxOf(it.amount, 0.0) }
    if (length <= 0 || invested <= 0) return null
    val parts = flows.map { it.amount to it.time.secondsTo(to) / length }

    // How much more than the closing value it all comes to, each unit of it grown to [growth].
    fun over(growth: Double): Double =
        opening * growth + parts.sumOf { (amount, share) -> amount * growth.pow(share) } - closing

    val lost = over(1.0)
    val step = if (lost < 0) GrowthStep else 1 / GrowthStep
    val near = generateSequence(1.0) { it * step }.take(GrowthSteps).firstOrNull { over(it * step) * lost <= 0 }
    return when {
        abs(lost) < invested * Hair -> 0.0
        near != null -> zeroBetween(near, near * step, ::over) - 1
        // Nothing left, and nothing taken out: no growth but 0 comes to that.
        closing == 0.0 && flows.none { it.amount < 0 } -> -1.0
        else -> null
    }
}

/** A return over a time [from] one moment [to] another, as the same a year. */
internal fun yearly(returned: Double, from: Instant, to: Instant): Double =
    (1 + returned).pow(SecondsInAYear / from.secondsTo(to)) - 1

/**
 * What the money invested returned a year, since the account's first move or update up to its last update; null until
 * that's a year or more, and without a rate.
 */
internal fun ValueHistory.yearlyReturn(converter: TimeConverter): Double? =
    returnBetween(opening(converter), standing(updates.lastIndex), converter, overYears = true)
        ?.takeIf { it.yearly }?.rate

/** What was returned: [rate] is [yearly], or of the whole time. */
internal class Returned(val rate: Double, val yearly: Boolean)

/**
 * What the money invested returned from one standing to a later one, cash left out; made yearly where it goes
 * [overYears], for a year or more, by its days. While nothing is invested no time counts: money put in at the end of a
 * year returned what it did since then, and all of it sold at its start, what it did until then.
 */
internal fun ValueHistory.returnBetween(
    from: Standing,
    to: Standing,
    converter: TimeConverter,
    overYears: Boolean,
): Returned? {
    val flows = investedBetween(from, to)
    val start = (if (from.value.signum() > 0) from.time else flows.firstOrNull()?.time) ?: return null
    val madeYearly = overYears && to.time.localDate(converter) >= start.localDate(converter).plusYears(1)
    // A return a year is the same with the time after it was all sold as without.
    val sold = flows.lastOrNull()?.takeIf { !madeYearly && to.value.signum() == 0 && it.amount < 0 }
    val end = sold?.time ?: to.time
    return periodReturn(from.value.toDouble(), flows, to.value.toDouble(), start, end)?.let { rate ->
        Returned(if (madeYearly) yearly(rate, start, end) else rate, madeYearly)
    }
}

/**
 * The money invested, or taken out of the investments, after one standing up to another, the oldest first: each change
 * of what's invested. Cash that an update finds spent was invested at some time since the update before. It counts from
 * as soon as it was there: from the update only, a year's gain would seem made without it.
 */
internal fun ValueHistory.investedBetween(from: Standing, to: Standing): List<Move> = buildList {
    var lastUpdate = from.step
    for (index in from.step + 1..to.step) {
        val step = steps[index]
        val change = step.invested - (steps.getOrNull(index - 1)?.invested ?: BigDecimal.ZERO)
        if (step.isUpdate && change.signum() > 0) {
            addAll(spentOver(steps.subList(lastUpdate, index), spent = change))
        } else if (change.signum() != 0) {
            add(Move(step.time, change.toDouble()))
        }
        if (step.isUpdate) lastUpdate = index
    }
}.sortedBy { it.time }

// The cash [spent] by the end of these [steps]: at each, as much of it as was there and none after it left short.
private fun spentOver(steps: List<HistoryStep>, spent: BigDecimal): List<Move> {
    val byEach = steps.dropLast(1).asReversed().runningFold(spent) { by, step -> minOf(by, step.cash) }.asReversed()
    return steps.mapIndexed { index, step ->
        Move(step.time, (byEach[index] - (byEach.getOrNull(index - 1) ?: BigDecimal.ZERO)).toDouble())
    }.filter { it.amount != 0.0 }
}

/** Finds where [of] is zero between [one] and [other], of a sign each. */
private inline fun zeroBetween(one: Double, other: Double, of: (Double) -> Double): Double {
    val isPositive = of(one) > 0
    var near = one
    var far = other
    repeat(Halvings) {
        val middle = (near + far) / 2
        if (of(middle) > 0 == isPositive) near = middle else far = middle
    }
    return far
}

private const val SecondsInAYear = 365.25 * 24 * 60 * 60

// Too little of the money invested to be more than what a sum of doubles is off by.
private const val Hair = 1e-12

// A growth is looked for a quarter more at a time, or that much less, up to a million times: beyond it, what came in
// last was hardly there, and a rate of it says nothing.
private const val GrowthStep = 1.25
private const val GrowthSteps = 62
private const val Halvings = 60
