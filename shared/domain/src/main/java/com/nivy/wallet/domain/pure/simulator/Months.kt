package com.nivy.wallet.domain.pure.simulator

import com.nivy.wallet.domain.pure.spending.Flow
import com.nivy.wallet.domain.pure.spending.chosen
import com.nivy.wallet.domain.pure.spending.median
import java.time.LocalDate
import java.time.YearMonth

/** A month of the past: all the money in, and the everyday spending, [card] of it what cards charged. */
data class PastMonth(val month: YearMonth, val income: Double, val everyday: Double, val card: Double = 0.0)

/**
 * Each of [months], with its days as the month's start day has them, in [flows]: all the money in,
 * and the everyday spending, the purchases made by choice. A planned payment's bill or a loan's
 * money isn't everyday spending; [flows] should hold no money in from a loan either. [charged] are
 * those of the [flows] a card charged, on the day it charged them.
 */
fun pastMonths(
    flows: List<Flow>,
    months: List<Pair<YearMonth, List<LocalDate>>>,
    charged: List<Flow> = emptyList(),
): List<PastMonth> = months.map { (month, days) ->
    val set = days.toSet()
    val inMonth = flows.filter { it.day in set }
    PastMonth(
        month = month,
        income = inMonth.filter { it.income }.sumOf { it.amount },
        everyday = inMonth.chosen().sumOf { it.amount },
        card = charged.filter { it.day in set }.chosen().sumOf { it.amount },
    )
}

/** Everyday spending after a day of a month: [other], paid otherwise, and [card], what cards charge. */
data class EverydayRest(val other: Double, val card: Double) {
    companion object {
        val None = EverydayRest(other = 0.0, card = 0.0)
    }
}

/** A month of the past, with what it still spent after each of its days, [byDay] by the day's index. */
data class PastRests(val month: YearMonth, val byDay: List<EverydayRest>)

/**
 * Each of [months], with its days as the month's start day has them, and what it still spent after
 * each of its days: the purchases made by choice in [flows] on its later days, as [pastMonths]
 * counts them, with those a card [charged] apart. One pass over the flows.
 */
fun pastRests(
    flows: List<Flow>,
    months: List<Pair<YearMonth, List<LocalDate>>>,
    charged: List<Flow> = emptyList(),
): List<PastRests> {
    // Where each day is: its month, and its place in it.
    val at = months.flatMapIndexed { m, (_, days) -> days.mapIndexed { i, day -> day to (m to i) } }.toMap()
    val spent = months.map { (_, days) -> DoubleArray(days.size) }
    val onCards = months.map { (_, days) -> DoubleArray(days.size) }
    flows.chosen().forEach { flow -> at[flow.day]?.let { (m, i) -> spent[m][i] += flow.amount } }
    charged.chosen().forEach { flow -> at[flow.day]?.let { (m, i) -> onCards[m][i] += flow.amount } }
    return months.mapIndexed { m, (month, days) ->
        val other = days.indices.map { spent[m][it] - onCards[m][it] }.sumsAfter()
        val card = onCards[m].toList().sumsAfter()
        PastRests(month, days.indices.map { EverydayRest(other = other[it], card = card[it]) })
    }
}

/**
 * What the [past] months still spent after the day at [index] of a month, the median month's of
 * each part. A month with fewer days spent nothing after its last.
 */
fun restsAfter(past: List<PastRests>, index: Int): EverydayRest {
    val rests = past.map { it.byDay.getOrNull(index) ?: EverydayRest.None }
    return EverydayRest(other = median(rests.map { it.other }) ?: 0.0, card = median(rests.map { it.card }) ?: 0.0)
}

// For each of the values, what those after it add up to.
private fun List<Double>.sumsAfter(): List<Double> =
    asReversed().runningFold(0.0) { sum, value -> sum + value }.asReversed().drop(1)

/** What planned payments have due in a month ahead: the money in, and out. */
data class PlannedMonth(val income: Double, val expenses: Double)

/**
 * What's known of a month already: paid, but dated in it after now, as a card's purchases are
 * until the day it charges them. [cash] is what it moves the balance by. Of it, [income] is the
 * money in, and [everyday] the purchases made by choice, [card] of them what cards charge.
 */
data class KnownMonth(val cash: Double, val income: Double, val everyday: Double, val card: Double) {
    companion object {
        val None = KnownMonth(cash = 0.0, income = 0.0, everyday = 0.0, card = 0.0)
    }
}

/**
 * What's known of each of [months] already, with its days: its [cash], what the balance will move
 * by in it; and what that is, [flows] as the past months count them, [charged] those of them a
 * card charged.
 */
fun knownMonths(
    cash: Map<YearMonth, Double>,
    flows: List<Flow>,
    months: List<Pair<YearMonth, List<LocalDate>>>,
    charged: List<Flow> = emptyList(),
): Map<YearMonth, KnownMonth> = pastMonths(flows, months, charged).associate {
    it.month to KnownMonth(cash = cash[it.month] ?: 0.0, income = it.income, everyday = it.everyday, card = it.card)
}

/**
 * A month ahead: the money in its planned payments bring, [plannedIncome], and [income], the past's
 * median month's when no income repeats among the planned payments, else none; what its planned
 * payments pay, [planned]; and its [everyday] spending, the past's median month's, [card] of it
 * what cards charge. What's paid already but dated in the month, [known], keeps these meanings.
 * Its money in is the [income] when it's more. Its purchases made by choice are the [everyday]
 * spending when they're more: a card's against [card], the others against the rest. Anything
 * else, such as a bill paid by card or money moved out of the wallet, is planned. The totals split
 * into what's known and the usual beyond it.
 */
data class UsualMonth(
    val month: YearMonth,
    val income: Double,
    val plannedIncome: Double,
    val planned: Double,
    val everyday: Double,
    val card: Double = 0.0,
    val known: KnownMonth = KnownMonth.None,
) {
    val moneyIn: Double get() = income + plannedIncome
    val spending: Double get() = planned + everyday

    /** Of the [spending], what's known: its purchases made by choice, and anything else that goes out. */
    val knownSpending: Double get() = known.everyday + known.cashOut

    /** Of the [moneyIn], what's known: its money in, and anything else that comes in. */
    val knownMoneyIn: Double get() = known.income + known.cashIn

    /** Of [planned], what the planned payments pay, without the known that goes out. */
    val usualPlanned: Double get() = planned - known.cashOut

    /** Of [everyday], what's usually spent beyond the known purchases. */
    val usualEveryday: Double get() = everyday - known.everyday

    /** Of [income], what usually comes in beyond the known money in. */
    val usualIncome: Double get() = income - known.income

    /** Of [plannedIncome], what the planned payments bring, without the known that comes in. */
    val usualPlannedIncome: Double get() = plannedIncome - known.cashIn
}

/**
 * The months [ahead], each with what [planned] has due in it and the everyday spending of [past]'s
 * median month, so that a holiday or a big purchase doesn't come again. The money in is what's
 * planned: with an income repeating among the planned payments, [incomeRepeats], only that, so that
 * pay entered by hand before it was planned doesn't count twice; without one, the median month's
 * money in too. What's [known] of a month counts once, as [UsualMonth] says. Null with fewer than
 * three months of the past.
 */
fun usualMonths(
    past: List<PastMonth>,
    ahead: List<YearMonth>,
    planned: Map<YearMonth, PlannedMonth>,
    incomeRepeats: Boolean,
    known: Map<YearMonth, KnownMonth> = emptyMap(),
): List<UsualMonth>? {
    if (past.size < MinPastMonths) return null
    val income = if (incomeRepeats) 0.0 else median(past.map { it.income }) ?: 0.0
    val everyday = median(past.map { it.everyday }) ?: 0.0
    val card = median(past.map { it.card }) ?: 0.0
    return ahead.map { month ->
        val due = planned[month]
        UsualMonth(
            month = month,
            income = income,
            plannedIncome = due?.income ?: 0.0,
            planned = due?.expenses ?: 0.0,
            everyday = everyday,
            card = card,
        ).withKnown(known[month])
    }
}

/**
 * What the rest of the current month likely adds to the savings, the month [expected] as the past
 * has it, with the planned payments still due: the money in not yet come by [incomeSoFar], and the
 * everyday spending not yet made by [everydaySoFar], with those planned payments. What cards
 * charge counts only against what they usually charge, [cardSoFar] of the spending so far; the
 * rest against the rest. Each part spends no less than past months still spent after today,
 * [rests]. What's [known] counts as come in or spent already; its cash isn't in this.
 */
fun restOfMonth(
    expected: UsualMonth,
    incomeSoFar: Double,
    everydaySoFar: Double,
    cardSoFar: Double = 0.0,
    known: KnownMonth = KnownMonth.None,
    rests: EverydayRest = EverydayRest.None,
): Double {
    // Each part: the usual less what's been spent so far, or what past months still spent after today
    // when more; then less what's known of it.
    val otherToCome = stillToCome(maxOf(rests.other, expected.other - (everydaySoFar - cardSoFar)), known.other)
    val cardToCome = stillToCome(maxOf(rests.card, expected.card - cardSoFar), known.card)
    return stillToCome(expected.income - incomeSoFar, known.income) + expected.plannedIncome -
        otherToCome - cardToCome - expected.planned
}

// This month ahead with what's [known] of it, as the rest of the current month counts it with nothing so far.
private fun UsualMonth.withKnown(known: KnownMonth?): UsualMonth {
    if (known == null) return this
    val charged = maxOf(card, known.card)
    return copy(
        income = maxOf(income, known.income),
        plannedIncome = plannedIncome + known.cashIn,
        planned = planned + known.cashOut,
        everyday = maxOf(other, known.other) + charged,
        card = charged,
        known = known,
    )
}

// Of the everyday spending, what's paid other than by card.
private val UsualMonth.other: Double get() = (everyday - card).coerceAtLeast(0.0)
private val KnownMonth.other: Double get() = (everyday - card).coerceAtLeast(0.0)

// What's known that's neither money in nor a purchase made by choice, as it moves the balance: what
// comes in, such as money moved into the wallet, and what goes out, such as a bill paid by card.
private val KnownMonth.rest: Double get() = cash - income + everyday
private val KnownMonth.cashIn: Double get() = rest.coerceAtLeast(0.0)
private val KnownMonth.cashOut: Double get() = (-rest).coerceAtLeast(0.0)

// What's still to come of a [rest], beyond what's [known] of it: none once the known is as much.
private fun stillToCome(rest: Double, known: Double): Double = (rest - known).coerceAtLeast(0.0)

/** How much of a month's money in goes out. */
enum class Pressure { Low, Moderate, High }

/**
 * The pressure of a month whose spending is [share] of its money in: low when a fifth or more of it
 * is left, moderate when less is, and high when more goes out than comes in.
 */
fun pressureOf(share: Double): Pressure = when {
    share <= LowShare -> Pressure.Low
    share <= WholeShare -> Pressure.Moderate
    else -> Pressure.High
}

/** A month ahead, [usual], with what a simulation [spent] and [received] in it. */
data class SimulatedMonth(val usual: UsualMonth, val spent: Double, val received: Double) {
    val month: YearMonth get() = usual.month

    /** Of the month's money in, the share that goes out with the simulation. */
    val share: Double get() = shareOf(usual.spending + spent, usual.moneyIn + received)

    /** Of the month's money in, the share that goes out without it. */
    val shareBefore: Double get() = shareOf(usual.spending, usual.moneyIn)

    val pressure: Pressure get() = pressureOf(share)

    /** What the month adds to the savings with the simulation. */
    val change: Double get() = usual.moneyIn + received - usual.spending - spent

    /** What the month adds to the savings without it. */
    val changeBefore: Double get() = usual.moneyIn - usual.spending
}

/** The [usual] months, with what [plan] spends and brings in in each. */
fun simulate(usual: List<UsualMonth>, plan: List<WhatIf>): List<SimulatedMonth> = usual.map { month ->
    SimulatedMonth(
        usual = month,
        spent = plan.sumOf { it.spentIn(month.month) },
        received = plan.sumOf { it.receivedIn(month.month) },
    )
}

/** Most months: [month], the earliest at the middle share with the simulation, and the middle share without. */
data class MostMonths(val month: SimulatedMonth, val shareBefore: Double)

/**
 * Most of [months]: the middle one by its share with the simulation, the earliest with that share,
 * and the middle share without it; of an even count, the lower middle one. Null without months.
 */
fun mostMonths(months: List<SimulatedMonth>): MostMonths? {
    if (months.isEmpty()) return null
    fun middle(shares: List<Double>) = shares.sorted()[(shares.size - 1) / 2]
    val share = middle(months.map { it.share })
    return MostMonths(month = months.first { it.share == share }, shareBefore = middle(months.map { it.shareBefore }))
}

// The share of [moneyIn] that [out] is: all of it and more when nothing comes in and something goes out.
private fun shareOf(out: Double, moneyIn: Double): Double = when {
    moneyIn > 0 -> out / moneyIn
    out > 0 -> Double.POSITIVE_INFINITY
    else -> 0.0
}

private const val MinPastMonths = 3

// A fifth of the money in left, and none.
private const val LowShare = 0.8
private const val WholeShare = 1.0
