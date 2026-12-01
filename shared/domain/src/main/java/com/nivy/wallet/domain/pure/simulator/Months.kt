package com.nivy.wallet.domain.pure.simulator

import com.nivy.wallet.domain.pure.spending.Flow
import com.nivy.wallet.domain.pure.spending.chosen
import com.nivy.wallet.domain.pure.spending.median
import java.time.LocalDate
import java.time.YearMonth

/** A month of the past: the money in that planned payments didn't bring, and the everyday spending. */
data class PastMonth(val month: YearMonth, val income: Double, val everyday: Double)

/**
 * Each of [months], with its days as the month's start day has them, in [flows]: the money in that
 * a planned payment didn't bring, and the everyday spending, the purchases made by choice. A
 * planned payment's bill or a loan's money isn't everyday spending; [flows] should hold no money
 * in from a loan either.
 */
fun pastMonths(flows: List<Flow>, months: List<Pair<YearMonth, List<LocalDate>>>): List<PastMonth> =
    months.map { (month, days) ->
        val inMonth = days.toSet().let { set -> flows.filter { it.day in set } }
        PastMonth(
            month = month,
            income = inMonth.filter { it.income && !it.recurring }.sumOf { it.amount },
            everyday = inMonth.chosen().sumOf { it.amount },
        )
    }

/** What planned payments have due in a month ahead: the money in, and out. */
data class PlannedMonth(val income: Double, val expenses: Double)

/**
 * A month ahead as the past has it: the money in its planned payments bring, [plannedIncome], and
 * the rest, [income], as the month of the past it's like brought; what its planned payments pay,
 * [planned]; and its [everyday] spending, as in that month. [from] is that month of the past; null
 * when there's none like it, and the past's median month counts.
 */
data class UsualMonth(
    val month: YearMonth,
    val income: Double,
    val plannedIncome: Double,
    val planned: Double,
    val everyday: Double,
    val from: YearMonth?,
) {
    val moneyIn: Double get() = income + plannedIncome
    val spending: Double get() = planned + everyday
}

/**
 * The months [ahead] as [past] went: each like the latest month of [past] at the same time of the
 * year, so that December's extra pay and August's holidays come again, or like their median month
 * when the past has none; with what [planned] has due in it. Null with fewer than three months of
 * the past.
 */
fun usualMonths(
    past: List<PastMonth>,
    ahead: List<YearMonth>,
    planned: Map<YearMonth, PlannedMonth>,
): List<UsualMonth>? {
    if (past.size < MinPastMonths) return null
    val typicalIncome = median(past.map { it.income }) ?: 0.0
    val typicalEveryday = median(past.map { it.everyday }) ?: 0.0
    return ahead.map { month ->
        val like = past.filter { it.month.month == month.month }.maxByOrNull { it.month }
        val due = planned[month]
        UsualMonth(
            month = month,
            income = like?.income ?: typicalIncome,
            plannedIncome = due?.income ?: 0.0,
            planned = due?.expenses ?: 0.0,
            everyday = like?.everyday ?: typicalEveryday,
            from = like?.month,
        )
    }
}

/**
 * What the rest of the current month likely adds to the savings, the month [expected] as the past
 * has it, with the planned payments still due: the money in not yet come by [incomeSoFar], and the
 * everyday spending not yet made by [everydaySoFar], with those planned payments.
 */
fun restOfMonth(expected: UsualMonth, incomeSoFar: Double, everydaySoFar: Double): Double =
    (expected.income - incomeSoFar).coerceAtLeast(0.0) + expected.plannedIncome -
        (expected.everyday - everydaySoFar).coerceAtLeast(0.0) - expected.planned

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
