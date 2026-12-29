package com.nivy.transactions.investment

import androidx.compose.runtime.Immutable
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.utils.showsAsZero
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.Duration
import java.time.Instant
import kotlin.math.abs

/** What a line of the graph comes to at a [time]. */
@Immutable
internal data class GraphPoint(val time: Instant, val amount: Double)

/** A part of the value's line, from one of its [points] to the next, [dotted] where no update came for long. */
@Immutable
internal data class ValueRun(val points: ImmutableList<GraphPoint>, val dotted: Boolean)

/** The time between two moments. */
@Immutable
internal data class TimeSpan(val from: Instant, val to: Instant)

/**
 * An update in the graph, the one at [index] of the history's: all the account was worth at [time], and its [gain]
 * then on the money [invested].
 */
@Immutable
internal data class GraphUpdate(
    val index: Int,
    val time: Instant,
    val total: Double,
    val gain: Double,
    val invested: Double,
)

/**
 * What the graph draws of an account's value [from] a time [to] another, each amount by its time ([place]).
 *
 * @property value the value's line, whose parts go on from one another. It goes straight from one update to the next,
 * but for a step where a tenth or more of what the account was worth moved in or out, and never below zero there. After
 * the last update, all that moves is a step, up to the balance now.
 * @property invested the corners of the line of the money invested, a step at a time.
 * @property putIn the same of all the money put in, with the cash that isn't invested; null without any to show.
 * @property losses when it was worth less than the money put in, the gain going evenly from an update's to the next's:
 * the rest of the graph is a gain. The lines alone don't tell: a step of the money invested can go over the straight
 * line of the value where nothing was lost. One too small to show isn't there.
 * @property gains whether it was worth more than the money put in at some time in it, by an amount that shows.
 * @property updates the updates in it, the oldest first.
 * @property endsNow whether it goes on to now, and its line to the balance.
 */
@Immutable
internal data class ValueGraph(
    val from: Instant,
    val to: Instant,
    val value: ImmutableList<ValueRun>,
    val invested: ImmutableList<GraphPoint>,
    val putIn: ImmutableList<GraphPoint>?,
    val losses: ImmutableList<TimeSpan>,
    val gains: Boolean,
    val updates: ImmutableList<GraphUpdate>,
    val endsNow: Boolean,
) {
    /** Whether any of it is a loss, to draw it and say so in its legend, as [gains] does of a gain. */
    val loses: Boolean get() = losses.isNotEmpty()

    /** Whether any of its line is dotted, to say why. */
    val dotted: Boolean get() = value.any { it.dotted }

    /** The amounts the value's line goes through, for the axis. */
    val valueAmounts: List<Double> get() = value.flatMap { run -> run.points.map { it.amount } }

    /** The amounts the lines under it go through, for the axis too where they're drawn. */
    val investedAmounts: List<Double> get() = (invested + putIn.orEmpty()).map { it.amount }

    /** Where a [time] is along the graph, evenly: 0 at its start, 1 at its end. */
    fun place(time: Instant): Float =
        if (from < to) share(from, time, to).toFloat().coerceIn(0f, 1f) else 1f
}

/** What the graph draws [from] a time [to] another, both between the first update and now, of amounts in [currency]. */
internal fun ValueHistory.graph(from: Instant, to: Instant, currency: NivyCurrency?) = ValueGraph(
    from = from,
    to = to,
    value = valueRuns(from, to),
    invested = corners(from, to) { it.invested.toDouble() },
    putIn = corners(from, to) { it.putIn.toDouble() }.takeIf {
        corners(from, to) { it.cash.toDouble() }.any { !it.amount.showsAsZero(currency) }
    },
    losses = losses(from, to, currency),
    gains = gainLine().within(from, to).any { it.amount > 0 && !it.amount.showsAsZero(currency) },
    updates = updates.withIndex().filter { it.value.time in from..to }.map { (index, update) ->
        GraphUpdate(index, update.time, update.total, gain = gain(update), invested = invested(update))
    }.toImmutableList(),
    endsNow = to == now,
)

// The value's line: from each update to the next, and from the last to now, those alike in one.
private fun ValueHistory.valueRuns(from: Instant, to: Instant): ImmutableList<ValueRun> {
    val parts = updates.indices.map { index ->
        val next = updates.getOrNull(index + 1)
        val points = if (next != null) between(updates[index], next) else sinceLast()
        val dotted = Duration.between(updates[index].time, next?.time ?: now) > LongWithoutUpdate
        ValueRun(points.within(from, to), dotted)
    }.filter { it.points.isNotEmpty() }
    // A single point is the start or the end of the part beside it, but in a graph of a single moment.
    val lines = parts.filter { it.points.size > 1 }.ifEmpty { parts.takeLast(1) }
    return lines.fold(emptyList<ValueRun>()) { runs, part ->
        val last = runs.lastOrNull()
        if (last?.dotted == part.dotted) {
            runs.dropLast(1) + last.copy(points = (last.points + part.points).withoutRepeats())
        } else {
            runs + part
        }
    }.toImmutableList()
}

// From an update to the next: straight, with the steps of what moved in or out at once.
private fun ValueHistory.between(one: ValueUpdate, next: ValueUpdate): List<GraphPoint> {
    val large = movesIn(one.time, next.time).filter { abs(it.amount) * LargeMoves >= one.total }
    var stepped = one.total.toBigDecimal()
    val drift = next.total.toBigDecimal() - stepped - large.sumOf { it.amount.toBigDecimal() }
    return buildList {
        add(GraphPoint(one.time, one.total))
        large.groupBy { it.time }.forEach { (time, moves) ->
            val drifted = drift * share(one.time, time, next.time).toBigDecimal()
            add(GraphPoint(time, (stepped + drifted).toDouble()))
            stepped += moves.sumOf { it.amount.toBigDecimal() }
            add(GraphPoint(time, (stepped + drifted).toDouble()))
        }
        add(GraphPoint(next.time, next.total))
    }.notBelowZero()
}

// From the last update to now: what moved, each a step.
private fun ValueHistory.sinceLast(): List<GraphPoint> {
    val last = updates.last()
    return buildList {
        add(GraphPoint(last.time, last.total))
        movesIn(last.time, now).map { it.time }.distinct().forEach { time ->
            add(GraphPoint(time, last().amount))
            add(GraphPoint(time, worth(time).toDouble()))
        }
        add(GraphPoint(now, worthNow))
    }
}

// What moved after a time, up to another.
private fun ValueHistory.movesIn(after: Instant, upTo: Instant): List<Move> =
    moves.subList(moves.countBy(after, Move::time), moves.countBy(upTo, Move::time))

// Where more was taken out than the straight line had come to, it stays at zero until it's above it again.
private fun List<GraphPoint>.notBelowZero(): List<GraphPoint> {
    if (none { it.amount < 0 }) return this
    return zipWithNext { one, next ->
        listOfNotNull(crossing(one, next)?.let { GraphPoint(it, 0.0) }, next.copy(amount = maxOf(next.amount, 0.0)))
    }.flatten().let { listOf(first()) + it }
}

// When the line from a point to the next goes through zero, unless they're both on one side of it or at one time.
private fun crossing(one: GraphPoint, next: GraphPoint): Instant? {
    if (one.time == next.time || (one.amount < 0) == (next.amount < 0)) return null
    val seconds = one.time.secondsTo(next.time) * (one.amount / (one.amount - next.amount))
    return one.time.plusMillis((seconds * MillisInASecond).toLong())
}

// The part of a line [from] a time [to] another, with what it comes to there: after any step at its start.
private fun List<GraphPoint>.within(from: Instant, to: Instant): ImmutableList<GraphPoint> {
    if (first().time > to || last().time < from) return persistentListOf()
    val entry = if (first().time < from) listOf(pointAt(from)) else emptyList()
    val inside = filter { it.time <= to && if (entry.isEmpty()) it.time >= from else it.time > from }
    val exit = if (last().time > to && inside.lastOrNull()?.time != to) listOf(pointAt(to)) else emptyList()
    return (entry + inside + exit).withoutRepeats()
}

// What a line that goes on after [time] comes to then, after any step at it.
private fun List<GraphPoint>.pointAt(time: Instant): GraphPoint {
    val index = indexOfLast { it.time <= time }
    val before = this[index]
    val after = getOrNull(index + 1)
    if (after == null || before.time == time) return GraphPoint(time, before.amount)
    return GraphPoint(time, before.amount + (after.amount - before.amount) * share(before.time, time, after.time))
}

private fun List<GraphPoint>.withoutRepeats(): ImmutableList<GraphPoint> =
    filterIndexed { index, point -> index == 0 || point != this[index - 1] }.toImmutableList()

// The corners of a step line of an amount of the account's: two at each of its steps, and one at each end.
private fun ValueHistory.corners(
    from: Instant,
    to: Instant,
    amount: (HistoryStep) -> Double,
): ImmutableList<GraphPoint> {
    // Of the steps at one time, what they come to.
    val stands = steps.zipWithNext { step, next -> step.takeIf { it.time < next.time } }.filterNotNull() + steps.last()
    var level = amount(stands.last { it.time <= from })
    return buildList {
        add(GraphPoint(from, level))
        stands.filter { it.time > from && it.time <= to }.forEach { step ->
            if (amount(step) != level) {
                add(GraphPoint(step.time, level))
                level = amount(step)
                add(GraphPoint(step.time, level))
            }
        }
        add(GraphPoint(to, level))
    }.withoutRepeats()
}

// The gain, going evenly from one update's to the next's, and staying at the last one's.
private fun ValueHistory.gainLine(): List<GraphPoint> =
    updates.map { GraphPoint(it.time, gain(it)) } + GraphPoint(now, gain(updates.last()))

// When the gain is below zero.
private fun ValueHistory.losses(from: Instant, to: Instant, currency: NivyCurrency?): ImmutableList<TimeSpan> =
    gainLine()
        .zipWithNext { one, next -> lossBetween(one, next, from, to) }
        .filterNotNull()
        .fold(emptyList<Loss>()) { all, loss ->
            val last = all.lastOrNull()
            if (last != null && last.to == loss.from) {
                all.dropLast(1) + Loss(last.from, loss.to, minOf(last.least, loss.least))
            } else {
                all + loss
            }
        }
        .filterNot { it.least.showsAsZero(currency) }
        .map { TimeSpan(it.from, it.to) }
        .toImmutableList()

/** A loss [from] a time [to] another, [least] being the lowest the gain gets. */
private class Loss(val from: Instant, val to: Instant, val least: Double)

private fun lossBetween(one: GraphPoint, next: GraphPoint, from: Instant, to: Instant): Loss? {
    if (one.amount >= 0 && next.amount >= 0) return null
    val zero = crossing(one, next)
    val start = maxOf(if (one.amount < 0) one.time else zero ?: next.time, from)
    val end = minOf(if (next.amount < 0) next.time else zero ?: one.time, to)
    if (start >= end) return null
    val line = listOf(one, next)
    return Loss(start, end, minOf(line.pointAt(start).amount, line.pointAt(end).amount))
}

/** How far a [time] is on the way [from] a time [to] a later one: 0 at the first, 1 at the second. */
internal fun share(from: Instant, time: Instant, to: Instant): Double = from.secondsTo(time) / from.secondsTo(to)

/** The seconds until a [later] time, below zero for an earlier one. */
internal fun Instant.secondsTo(later: Instant): Double =
    with(Duration.between(this, later)) { seconds + nano / NanosInASecond }

// Six months and a bit: updates twice a year aren't long apart.
private val LongWithoutUpdate = Duration.ofDays(183)

// What moves at once is a step where so many of it, or fewer, come to what the account was worth: from a tenth of it.
private const val LargeMoves = 10
private const val MillisInASecond = 1_000
private const val NanosInASecond = 1e9
