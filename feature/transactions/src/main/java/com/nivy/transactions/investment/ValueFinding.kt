package com.nivy.transactions.investment

import androidx.compose.runtime.Immutable
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.localDate
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** What's said under an investment's graph. */
@Immutable
internal sealed interface ValueFinding {
    /** Over all of a year or more: what the money invested returned a year, [asOf] the last update, 0.1 for 10%. */
    data class Yearly(val rate: Double, val asOf: Instant) : ValueFinding {
        /** Whether it lost, a sign its [percent] doesn't have. */
        val lost: Boolean get() = rate < 0

        /** The rate rounded to whole percent, without its sign: 0 for a tiny one. */
        val percent: Int get() = (abs(rate) * Percent).roundToInt()
    }

    /**
     * How much more an account gained on the money put in, or lost, below zero, [since] a time [until] another, null
     * for the last update; and the money [invested] meanwhile, or taken out of its investments, below zero.
     */
    data class Gained(
        val amount: Double,
        val since: Instant,
        val until: Instant?,
        val invested: Double,
    ) : ValueFinding {
        val lost: Boolean get() = amount < 0
    }

    /** With no more than one of the [updates] a gain is counted between: how many there are, 0 or 1. */
    data class TooFew(val updates: Int) : ValueFinding
}

/**
 * What's said of a range [shown], [drawn] being the time of it that's drawn, null without any, and [yearly] the return
 * a year of all of it, if there's one.
 */
internal fun ValueHistory.finding(
    shown: ValueRange,
    drawn: TimeSpan?,
    yearly: Double?,
    converter: TimeConverter,
): ValueFinding = when {
    drawn == null -> ValueFinding.TooFew(updates = 0)
    shown != ValueRange.All -> gainedBetween(drawn.from, drawn.to, converter)
    yearly != null -> ValueFinding.Yearly(yearly, asOf = updates.last().time)
    else -> gainedInAll(converter)
}

// Of an account valued before anything moved, what it gained since: what it was worth then isn't a gain.
private fun ValueHistory.gainedInAll(converter: TimeConverter): ValueFinding {
    val opening = opening(converter)
    val last = standing(updates.lastIndex)
    if (opening.step == last.step) return ValueFinding.TooFew(updates.size)
    return gained(opening, last)
}

private fun ValueHistory.gainedBetween(from: Instant, to: Instant, converter: TimeConverter): ValueFinding {
    val inside = updates.indices.filter { updates[it].time in from..to }
    val last = inside.lastOrNull() ?: return ValueFinding.TooFew(updates = 0)
    val before = (updates.countBy(from, ValueUpdate::time) - 1).takeIf { index ->
        index in 0..<last && updates[index].isNear(from, converter)
    }
    val first = before ?: inside.first()
    return if (first < last) gained(standing(first), standing(last)) else ValueFinding.TooFew(inside.size)
}

// Whether an update says what the account was worth at a [time] after it: by its day, up to 31 days before.
private fun ValueUpdate.isNear(time: Instant, converter: TimeConverter): Boolean =
    ChronoUnit.DAYS.between(this.time.localDate(converter), time.localDate(converter)) <= DaysNear

private fun ValueHistory.gained(from: Standing, to: Standing) = ValueFinding.Gained(
    amount = (to.gain - from.gain).toDouble(),
    since = from.time,
    until = to.time.takeIf { to.step < standing(updates.lastIndex).step },
    invested = (to.invested - from.invested).toDouble(),
)

private const val DaysNear = 31
private const val Percent = 100
