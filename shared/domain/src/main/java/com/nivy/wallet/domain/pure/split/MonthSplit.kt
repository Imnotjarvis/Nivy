package com.nivy.wallet.domain.pure.split

import com.nivy.data.model.primitive.ColorInt
import androidx.compose.runtime.Immutable
import com.nivy.wallet.domain.pure.data.LeftOut
import kotlinx.collections.immutable.ImmutableList
import java.time.LocalDate

/**
 * A month's salary split into its buckets, amounts in the base currency. The bills come out of it
 * first, then what's moved to investments and what's set aside; the rest is the spending money,
 * free to spend. Until a salary is set it's 0, and there's nothing to split.
 */
@Immutable
data class MonthSplit(
    val salary: Double,
    val bills: Bills,
    val investments: Investments,
    /** What's kept locked, not to be spent. */
    val setAside: Double,
    /** The month's first day, and how many [days] it has. */
    val firstDay: LocalDate,
    val days: Int,
    /** Whether today is one of the month's days. */
    val current: Boolean,
    /**
     * What was spent by choice on each day so far, from the first: to today in the current month,
     * every day of a past one, none of a month that hasn't started.
     */
    val spentByDay: ImmutableList<Double>,
    /**
     * What was spent by choice and is already paid, on each day still to come: what a card charges
     * later in the month. After today in the current month, every day of a month that hasn't
     * started, none of one that's over.
     */
    val chargedLaterByDay: ImmutableList<Double>,
    /** What was spent by choice, by category, most first. */
    val whereItWent: ImmutableList<CategorySpend>,
    /** What comes in in the month: paid, or still planned in it, into the accounts in the balance. */
    val income: Double = 0.0,
    /** Whether the [salary] is the month's [income], rather than a fixed amount. */
    val fromIncome: Boolean = false,
    /**
     * What the month's transactions left out of the statistics would have counted: as [spent]
     * ([LeftOut.spending]), as [bills], paid or still due ([LeftOut.bills]), as [income] into the
     * accounts in the balance, paid or planned ([LeftOut.income]), and as investments, moved into them,
     * made or planned ([LeftOut.invested]), or taken back out of them ([LeftOut.withdrawn]).
     */
    val leftOut: LeftOut = LeftOut(),
) {
    /** The days so far, today among them. */
    val elapsed: Int get() = spentByDay.size

    /** The days still to come, after today: as the month page's free to spend counts them. */
    val daysLeft: Int get() = days - elapsed

    /** What's free to spend in the month: the salary less the other buckets. */
    val free: Double get() = salary - bills.total - investments.total - setAside

    /** What was spent by choice and is charged later in the month. */
    val chargedLater: Double get() = chargedLaterByDay.sum()

    /** What was spent by choice: everything but the bills, so far and charged later in the month. */
    val spent: Double get() = spentByDay.sum() + chargedLater

    /** What's left to spend freely: below zero once more was spent than was free. */
    val left: Double get() = free - spent

    /** What's left for each day still to come; null on the month's last day and after it. */
    val leftADay: Double? get() = leftADayWith(carried = 0.0)

    /**
     * What's [left] once what earlier months [carried] over counts: what they went over takes from it
     * in full, while what they saved doesn't add to it, a cushion and not more to spend each day.
     */
    fun leftWith(carried: Double): Double = left + minOf(carried, 0.0)

    /** [leftWith] what earlier months [carried], for each day still to come, null as [leftADay] is. */
    fun leftADayWith(carried: Double): Double? = if (daysLeft > 0) leftWith(carried) / daysLeft else null

    /** How far ahead of an even pace, which spends the same every day, the month is: behind it below zero. */
    val aheadOfEvenPace: Double get() = left - free * daysLeft / days

    /** What doesn't get spent: what's invested and what's set aside. */
    val putAway: Double get() = investments.total + setAside
}

/** The month's bills: what planned payments [paid] so far, and the ones still [due] that count in it. */
@Immutable
data class Bills(val paid: Double, val due: ImmutableList<DueBill>) {
    val stillDue: Double get() = due.sumOf { it.amount }
    val total: Double get() = paid + stillDue
}

/**
 * A planned payment still due, on the [day] it counts on, in the month: a card's on the day it's charged.
 * It has its [title], or its category's name when it has none.
 */
@Immutable
data class DueBill(val day: LocalDate, val title: String?, val account: String?, val amount: Double)

/**
 * What goes to investments in the month: what was [moved] into accounts of the investment type,
 * less what came back out of them, and the [planned] transfers into them still due. [accounts] are
 * the ones it went or goes into, by name.
 */
@Immutable
data class Investments(val moved: Double, val planned: Double, val accounts: ImmutableList<String>) {
    val total: Double get() = moved + planned
}

/** What was spent by choice in a category, with its [color]; [name] is null for what has none. */
@Immutable
data class CategorySpend(val name: String?, val amount: Double, val color: ColorInt? = null)
