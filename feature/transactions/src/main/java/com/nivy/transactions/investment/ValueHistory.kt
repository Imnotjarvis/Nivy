package com.nivy.transactions.investment

import androidx.compose.runtime.Immutable
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.localDate
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.math.BigDecimal
import java.time.Instant

// An investment account's history: what it was worth at each value entered, and the money moved in and out.
// The rules are AccountBalanceUseCase's, for any time without asking for it again.

/** A value entered: at [time] the account's investments were worth [value], with [cash] beside them, 0 without any. */
@Immutable
data class ValueUpdate(val time: Instant, val value: Double, val cash: Double = 0.0) {
    /** All the account was worth. */
    val total: Double get() = (value.toBigDecimal() + cash.toBigDecimal()).toDouble()
}

/** Money moved at [time]: [amount] into the account, or out of it below zero. */
@Immutable
data class Move(val time: Instant, val amount: Double)

/**
 * An investment account's [updates] and the [moves] of its money, as of [now]: the oldest first, and none after now, as
 * [valueHistory] makes one. Its amounts are added up as they're written, not as doubles are, so that a gain of nothing
 * is 0, not a hair under. What moves at the very time of an update is in it.
 */
@Immutable
data class ValueHistory(
    val updates: ImmutableList<ValueUpdate>,
    val moves: ImmutableList<Move>,
    val now: Instant,
) {
    /** How the account stood after each move and each update, in their order. */
    internal val steps: List<HistoryStep> by lazy { historySteps(updates, moves) }

    /** The money put in by [at], less what was taken out. */
    fun putIn(at: Instant): Double = exactPutIn(at).toDouble()

    /** Of the money put in, what isn't invested [at] a time: none before the first update. */
    fun cash(at: Instant): Double = stepAt(at)?.cash?.toDouble() ?: 0.0

    /** Of the money put in, what's invested [at] a time. */
    fun invested(at: Instant): Double = stepAt(at)?.invested?.toDouble() ?: 0.0

    /** Of the money put in by an [update], what was invested. */
    fun invested(update: ValueUpdate): Double = (exactPutIn(update.time) - update.cash.toBigDecimal()).toDouble()

    /** How much more the account was worth at an [update] than the money put in by then; less, below zero. */
    fun gain(update: ValueUpdate): Double = exactGain(update).toDouble()

    /** What the account is worth now, as its page's header has it: the last update, and what moved since. */
    val worthNow: Double get() = worth(now).toDouble()

    /** What it's worth [at] a time: the last update by then and what moved since, or before any, the money put in. */
    internal fun worth(at: Instant): BigDecimal {
        val last = updates.getOrNull(updates.countBy(at, ValueUpdate::time) - 1)
        return exactPutIn(at) + (last?.let(::exactGain) ?: BigDecimal.ZERO)
    }

    internal fun exactGain(update: ValueUpdate): BigDecimal =
        update.value.toBigDecimal() + update.cash.toBigDecimal() - exactPutIn(update.time)

    internal fun exactPutIn(at: Instant): BigDecimal = stepAt(at)?.putIn ?: BigDecimal.ZERO

    private fun stepAt(at: Instant): HistoryStep? = steps.getOrNull(steps.countBy(at, HistoryStep::time) - 1)
}

/** How an account stands after a move or an update at [time]: the money [putIn] by then, and what of it is [cash]. */
internal class HistoryStep(val time: Instant, val putIn: BigDecimal, val cash: BigDecimal, val isUpdate: Boolean) {
    val invested: BigDecimal get() = putIn - cash
}

/**
 * How an account stands where a gain or a return is counted from or to, after the step at [step]: what its investments
 * are worth without its cash, and how much more that is than the money invested.
 */
internal class Standing(val time: Instant, val step: Int, val value: BigDecimal, val gain: BigDecimal) {
    val invested: BigDecimal get() = value - gain
}

/** An account's history from its [updates] and [moves], in any order, less moves of nothing and what's after [now]. */
fun valueHistory(updates: List<ValueUpdate>, moves: List<Move>, now: Instant) = ValueHistory(
    updates = updates.filter { it.time <= now }.sortedBy { it.time }.toImmutableList(),
    moves = moves.filter { it.time <= now && it.amount != 0.0 }.sortedBy { it.time }.toImmutableList(),
    now = now,
)

/** How the account stands at the update at [index]. */
internal fun ValueHistory.standing(index: Int): Standing {
    // After the moves at its time, and the updates before it.
    val update = updates[index]
    val step = moves.countBy(update.time, Move::time) + index
    return Standing(update.time, step, update.value.toBigDecimal(), exactGain(update))
}

/**
 * Where all the account gained is counted from: its first move, when nothing was in it; or its first update, when that
 * comes first, whose value was there already. One entered on the day of the first move, though before it, is of the
 * money moved: a transfer added after its value has the later time.
 */
internal fun ValueHistory.opening(converter: TimeConverter): Standing {
    val firstMove = moves.firstOrNull()?.time
    val valuedFirst = firstMove == null ||
        updates.first().time.localDate(converter) < firstMove.localDate(converter)
    return if (valuedFirst) {
        standing(0)
    } else {
        Standing(steps.first().time, step = BeforeAll, value = BigDecimal.ZERO, gain = BigDecimal.ZERO)
    }
}

/** How many of these, the oldest first, are [at] a time or before it. */
internal inline fun <T> List<T>.countBy(at: Instant, crossinline time: (T) -> Instant): Int =
    binarySearch { if (time(it) <= at) -1 else 1 }.inv()

// Where an update left cash, what moves in after it waits as cash too, and what's taken out comes from the cash first.
private fun historySteps(updates: List<ValueUpdate>, moves: List<Move>): List<HistoryStep> {
    var putIn = BigDecimal.ZERO
    var putInThen = BigDecimal.ZERO
    var cashThen = BigDecimal.ZERO
    var next = 0
    return buildList(updates.size + moves.size) {
        fun addMove(move: Move) {
            putIn += move.amount.toBigDecimal()
            val left = if (cashThen.signum() > 0) cashThen + putIn - putInThen else BigDecimal.ZERO
            add(HistoryStep(move.time, putIn, cash = left.max(BigDecimal.ZERO), isUpdate = false))
        }
        updates.forEach { update ->
            while (next < moves.size && moves[next].time <= update.time) addMove(moves[next++])
            putInThen = putIn
            cashThen = update.cash.toBigDecimal()
            add(HistoryStep(update.time, putIn, cashThen, isUpdate = true))
        }
        while (next < moves.size) addMove(moves[next++])
    }
}

/** The step before all of them, when nothing had moved. */
internal const val BeforeAll = -1
