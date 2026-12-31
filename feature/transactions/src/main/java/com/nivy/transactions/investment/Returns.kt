package com.nivy.transactions.investment

import com.nivy.base.time.TimeConverter
import com.nivy.base.time.localDate
import java.math.BigDecimal
import java.time.Duration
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
 * What the money invested returned a year, from when there first was any up to the last update; null until that's a
 * year or more, and without a rate.
 */
internal fun ValueHistory.yearlyReturn(converter: TimeConverter): Double? =
    returnBetween(opening(converter), standing(updates.lastIndex), converter, overYears = true)
        ?.takeIf { it.yearly }?.rate

/** What was returned: [rate] is [yearly], or of the whole time. */
internal class Returned(val rate: Double, val yearly: Boolean)

/**
 * What the money invested returned from one standing to a later one, cash left out; made yearly where it goes
 * [overYears], for a year or more, by its days. Else no time counts while nothing is invested: money put in at the end
 * of a year returned what it did since then, and all of it sold at its start, what it did until then. Null when
 * nothing was invested.
 */
internal fun ValueHistory.returnBetween(
    from: Standing,
    to: Standing,
    converter: TimeConverter,
    overYears: Boolean,
): Returned? {
    val stretches = stretchesBetween(from, to)
    val flows = stretches.flatMap { it.flows }
    val start = stretches.firstOrNull { it.since < it.until }?.since ?: return null
    val madeYearly = overYears && to.time.localDate(converter) >= start.localDate(converter).plusYears(1)

    // One made yearly goes by all of the time.
    fun counted(time: Instant) = if (madeYearly) time else start + stretches.investedBy(time)
    val counting = flows.map { it.copy(time = counted(it.time)) }
    val end = counted(to.time)
    return periodReturn(from.value.toDouble(), counting, to.value.toDouble(), start, end)?.let { rate ->
        Returned(if (madeYearly) yearly(rate, start, end) else rate, madeYearly)
    }
}

/**
 * From one update to the next: the [flows] into the investments, and out of them, and the time something was invested,
 * [since] more was put in after one worth 0, and [until] the last was taken out before one worth 0. With nothing put in
 * after one worth 0, it's no time at all.
 */
private class Stretch(val flows: List<Move>, val since: Instant, val until: Instant)

// For how long something was invested, by a [time].
private fun List<Stretch>.investedBy(time: Instant): Duration = fold(Duration.ZERO) { sum, stretch ->
    sum + maxOf(Duration.ZERO, Duration.between(stretch.since, minOf(time, stretch.until)))
}

private fun ValueHistory.stretchesBetween(from: Standing, to: Standing): List<Stretch> {
    val updates = (from.step + 1..to.step).filter { steps[it].value != null }
    return (listOf(from.step) + updates).zipWithNext { last, next ->
        val changes = changesBetween(last, next)
        // A value entered just before the first transfer is of that money, which counts once it's moved.
        val opening = if (last > 0) steps[last].value else from.value
        lessWaiting(changes, next)?.let { stretch(last, next, it) }
            ?.takeIf { it.isLikely(opening, steps[next].value) }
            ?: stretch(last, next, changes)
    }
}

private fun ValueHistory.stretch(last: Int, next: Int, flows: List<Move>): Stretch {
    val end = steps[next].time
    return Stretch(
        flows = flows,
        since = steps.getOrNull(last)?.takeIf { it.hasValue }?.time
            ?: flows.firstOrNull { it.amount > 0 }?.time ?: end,
        until = flows.lastOrNull()?.takeIf { it.amount < 0 && !steps[next].hasValue }?.time ?: end,
    )
}

// The [changes] of what's invested, by the update at the step [next], less the money that only waited; null when that
// finds no more cash than was known. The cash it finds can have waited since it was moved in, or come from a sale. It
// counts as the latest money moved in, still waiting, but for what was taken out again, and only the rest as sold.
private fun ValueHistory.lessWaiting(changes: List<Move>, next: Int): List<Move>? {
    var found = steps[next].cash - (steps.getOrNull(next - 1)?.cash ?: BigDecimal.ZERO)
    if (found.signum() <= 0) return null
    var takenOut = BigDecimal.ZERO
    val moved = changes.dropLast(1).asReversed().map { move ->
        val amount = move.amount.toBigDecimal()
        val waited = (amount - takenOut).max(BigDecimal.ZERO).min(found)
        takenOut = (takenOut - amount).max(BigDecimal.ZERO)
        found -= waited
        Move(move.time, (amount - waited).toDouble())
    }.asReversed()
    return (moved + Move(steps[next].time, -found.toDouble())).filter { it.amount != 0.0 }
}

// Whether what was invested can have become the [closing] value, from the [opening] one. If not, more was invested.
private fun Stretch.isLikely(opening: BigDecimal?, closing: BigDecimal?): Boolean {
    val one = opening?.toDouble() ?: 0.0
    val other = closing?.toDouble() ?: 0.0
    val returned = if (flows.isEmpty() && one == other) 0.0 else periodReturn(one, flows, other, since, until)
    return returned != null && 1 + returned in 1 / MostGrowth..MostGrowth
}

// Each change of what's invested, from the update at the step [last] to the one at [next]. Cash that an update finds
// spent was invested at some time since the one before. It counts from as soon as it was there: from the update only, a
// year's gain would seem made without it. Where the update is worth 0, nothing was bought with it, as with a fee.
private fun ValueHistory.changesBetween(last: Int, next: Int): List<Move> = (last + 1..next).flatMap { index ->
    val step = steps[index]
    val change = step.invested - (steps.getOrNull(index - 1)?.invested ?: BigDecimal.ZERO)
    when {
        change.signum() == 0 -> emptyList()
        change.signum() > 0 && index == next && step.hasValue -> spentOver(steps.subList(last, next), spent = change)
        else -> listOf(Move(step.time, change.toDouble()))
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

// From one update to the next, money invested hardly returns more than half, or loses more than a third. With 1,000
// moved in, and 300 found with 998.50 of cash, it's not that 1.50 became 300: the 1,000 were invested, and mostly sold.
private const val MostGrowth = 1.5

// Too little of the money invested to be more than what a sum of doubles is off by.
private const val Hair = 1e-12

// A growth is looked for a quarter more at a time, or that much less, up to a million times: beyond it, what came in
// last was hardly there, and a rate of it says nothing.
private const val GrowthStep = 1.25
private const val GrowthSteps = 62
private const val Halvings = 60
