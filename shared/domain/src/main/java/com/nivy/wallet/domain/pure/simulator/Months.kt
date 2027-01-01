package com.nivy.wallet.domain.pure.simulator

import com.nivy.wallet.domain.pure.spending.Flow
import com.nivy.wallet.domain.pure.spending.chosen
import com.nivy.wallet.domain.pure.spending.median
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A month of the past: all the money in, [repeating] of it what repeating planned payments brought,
 * and the everyday spending, [card] of it what cards charged. [incomes] are those the money in is made
 * of, but for what the plans that still go on brought; unless given, one by hand and one of an ended plan.
 */
data class PastMonth(
    val month: YearMonth,
    val income: Double,
    val everyday: Double,
    val card: Double = 0.0,
    val repeating: Double = 0.0,
    val incomes: List<PastIncome> =
        listOf(PastIncome(income - repeating), PastIncome(repeating, ended = true)).filter { it.amount > 0 },
)

/** An income of a past month, entered by hand or, when [ended], brought by a repeating plan that has ended since. */
data class PastIncome(val amount: Double, val ended: Boolean = false)

/**
 * Each of [months], with its days as the month's start day has them, in [flows]: all the money in,
 * and the everyday spending, the purchases made by choice. A planned payment's bill or a loan's
 * money isn't everyday spending; [flows] should hold no money in from a loan either. [charged] are
 * those of the [flows] a card charged, on the day it charged them, and [repeating] those that repeating
 * planned payments brought in, [ended] of them by plans that have ended since.
 */
fun pastMonths(
    flows: List<Flow>,
    months: List<Pair<YearMonth, List<LocalDate>>>,
    charged: List<Flow> = emptyList(),
    repeating: List<Flow> = emptyList(),
    ended: List<Flow> = emptyList(),
): List<PastMonth> = months.map { (month, days) ->
    val set = days.toSet()
    val inMonth = flows.filter { it.day in set }
    val incomes = inMonth.filter { it.income }
    val planned = repeating.filter { it.day in set }
    PastMonth(
        month = month,
        income = incomes.sumOf { it.amount },
        everyday = inMonth.chosen().sumOf { it.amount },
        card = charged.filter { it.day in set }.chosen().sumOf { it.amount },
        repeating = planned.sumOf { it.amount },
        incomes = (incomes - planned.toSet()).map { PastIncome(it.amount) } +
            ended.filter { it.day in set }.map { PastIncome(it.amount, ended = true) },
    )
}

/** Everyday spending after a day of a month: [other], paid otherwise, and [card], what cards charge. */
data class EverydayRest(val other: Double, val card: Double) {
    companion object {
        val None = EverydayRest(other = 0.0, card = 0.0)
    }
}

/** A month of the past, with what it still spent after each of its days, [byDay] by the day's index. */
data class PastRests(val byDay: List<EverydayRest>)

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
    return months.mapIndexed { m, (_, days) ->
        val other = days.indices.map { spent[m][it] - onCards[m][it] }.sumsAfter()
        val card = onCards[m].toList().sumsAfter()
        PastRests(days.indices.map { EverydayRest(other = other[it], card = card[it]) })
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

/** What planned payments bring and pay in a month ahead: the money in, and out. */
data class PlannedMonth(val income: Double, val expenses: Double)

/**
 * An income that repeats among the planned payments: what it brings in an ordinary month, in so many
 * [times], [from] a month on; and the past months its plan paid it in, [paidIn].
 */
data class RepeatingIncome(
    val from: YearMonth,
    val aMonth: Double,
    val times: Double = 1.0,
    val paidIn: Set<YearMonth> = emptySet(),
)

/**
 * What's known of a month already: paid, but dated in it after now, as a card's purchases are
 * until the day it charges them. [cash] is what it moves the balance by. Of it, [income] is the
 * money in, [repeating] of it what repeating planned payments brought, and [everyday] the purchases
 * made by choice, [card] of them what cards charge.
 */
data class KnownMonth(
    val cash: Double,
    val income: Double,
    val everyday: Double,
    val card: Double,
    val repeating: Double = 0.0,
) {
    companion object {
        val None = KnownMonth(cash = 0.0, income = 0.0, everyday = 0.0, card = 0.0)
    }
}

/**
 * What's known of each of [months] already, with its days: its [cash], what the balance will move
 * by in it; and what that is, [flows] as the past months count them, [charged] those of them a
 * card charged and [repeating] those that repeating planned payments brought in.
 */
fun knownMonths(
    cash: Map<YearMonth, Double>,
    flows: List<Flow>,
    months: List<Pair<YearMonth, List<LocalDate>>>,
    charged: List<Flow> = emptyList(),
    repeating: List<Flow> = emptyList(),
): Map<YearMonth, KnownMonth> = pastMonths(flows, months, charged, repeating).associate {
    it.month to KnownMonth(
        cash = cash[it.month] ?: 0.0,
        income = it.income,
        everyday = it.everyday,
        card = it.card,
        repeating = it.repeating,
    )
}

/**
 * A month ahead: the money in its planned payments bring, [plannedIncome], and [income], the usual
 * pay, the past's median month's, or what the planned income leaves of it, as [usualMonths] says; what
 * its planned payments pay, [planned]; and its [everyday] spending, the past's median month's, [card]
 * of it what cards charge. What's paid already but dated in the month, [known], keeps these meanings.
 * Its money in is the [income] when it's more, and what repeating planned payments brought of it comes
 * on top of the usual pay. Its purchases made by choice are the [everyday] spending when they're more:
 * a card's against [card], the others against the rest. Anything else, such as a bill paid by card or
 * money moved out of the wallet, is planned. The totals split into what's known and the usual beyond it.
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
 * The months [ahead], each with what [planned] has in it and the everyday spending of [past]'s
 * median month, so that a holiday or a big purchase doesn't come again. The money in is what's planned
 * and the usual pay, the median month's money in without the incomes that the [repeating] planned ones are,
 * so that each counts once, entered by hand or planned ([UsualPay]). What's [known] of a month
 * counts once, as [UsualMonth] says. Null with fewer than three months of the past.
 */
fun usualMonths(
    past: List<PastMonth>,
    ahead: List<YearMonth>,
    planned: Map<YearMonth, PlannedMonth>,
    repeating: List<RepeatingIncome> = emptyList(),
    known: Map<YearMonth, KnownMonth> = emptyMap(),
): List<UsualMonth>? {
    if (past.size < MinPastMonths) return null
    val everyday = median(past.map { it.everyday }) ?: 0.0
    val card = median(past.map { it.card }) ?: 0.0
    val usual = UsualPay(past, repeating)
    return ahead.map { month ->
        val due = planned[month]
        UsualMonth(
            month = month,
            income = usual.inMonth(month),
            plannedIncome = due?.income ?: 0.0,
            planned = due?.expenses ?: 0.0,
            everyday = everyday,
            card = card,
        ).withKnown(known[month])
    }
}

/**
 * The usual pay beside the planned incomes [plans]: the [past]'s median month of what was entered by hand, without
 * the incomes that are planned by now, each plan having its [Place] among them. A side job, a rent received or a
 * yearly income that's new has none, and adds to the rest.
 */
private class UsualPay(past: List<PastMonth>, plans: List<RepeatingIncome>) {
    // Each month's incomes that aren't planned. Those of ended plans come first, as a new plan more likely follows
    // one of them than an income entered by hand of the same amount.
    private val left = past.associate { it.month to it.incomes.sortedByDescending(PastIncome::ended).toMutableList() }
    private val places: List<Place>

    // How many months there are since a plan that has ended last brought anything.
    private val sinceEnded = past.takeLastWhile { it.incomes.none(PastIncome::ended) }.size

    init {
        val unplaced = plans.sortedBy { it.from }.flatMap { it.payments() }.toMutableList()
        places = generateSequence { placeOf(unplaced, left) }.onEach { place ->
            place.plans.forEach(unplaced::remove)
            place.incomes.forEach { (month, incomes) -> incomes.forEach(left.getValue(month)::remove) }
        }.toList()
    }

    /**
     * What it is in a [month] ahead, the incomes of plans that start later still in it. What a plan brought before it
     * ended isn't in it, unless as much has come in by hand since, in the median month of three or more.
     */
    fun inMonth(month: YearMonth): Double {
        val byHand = left.map { (past, incomes) -> incomes.byHand() + places.sumOf { it.leftIn(past, until = month) } }
        val withEnded = left.values.zip(byHand) { incomes, amount -> amount + incomes.filter { it.ended }.total() }
        val usual = median(byHand) ?: 0.0
        if (sinceEnded < MinPastMonths) return usual
        return (median(byHand.takeLast(sinceEnded)) ?: 0.0).coerceIn(usual, median(withEnded))
    }
}

/**
 * Where one of the [plans] is in what's [left] of the past, or all of them together. First whichever is nearest: an
 * income near to what one brings, or all that was entered by hand if one brings, or all of them do, the same, a pay
 * in parts. Then an income near to what they bring together, a pay planned as two. Then all that was entered by hand,
 * if one brings, or all of them do, nearly as much or more, but not twice as much: a better job.
 */
private fun placeOf(plans: List<RepeatingIncome>, left: Map<YearMonth, List<PastIncome>>): Place? {
    val monthly = plans.filter { it.times >= 1 }
    val own = plans.map { Place(listOf(it), left.monthsFor(it)) }.filter { it.share in Near }
    val whole = (monthly.map(::listOf) + listOf(monthly)).map { Place(it, left, whole = true) }
    return (own + whole.filter { it.share in Same }).minByOrNull { it.apart }
        ?: Place(monthly, left).takeIf { it.share in Near }
        ?: whole.firstOrNull { it.share in NearOrMore }
}

// The months to look for a [plan]'s income in: all of them, but for one that comes less than once a month those that
// have an income near to it, or none if that's more often than it comes, as it's another income then.
private fun Map<YearMonth, List<PastIncome>>.monthsFor(plan: RepeatingIncome): Map<YearMonth, List<PastIncome>> {
    if (plan.times >= 1) return this
    val near = filterValues { incomes -> incomes.any { plan.aMonth / it.amount in Near } }
    return near.takeIf { it.size <= plan.times * size + 1 }.orEmpty()
}

/**
 * The incomes that some [plans] are in the past, of what's [left] of each month: the nearest to what they bring
 * together or, if [whole], all that was entered by hand. A month in which a plan paid has its income already.
 */
private class Place(
    val plans: List<RepeatingIncome>,
    left: Map<YearMonth, List<PastIncome>>,
    whole: Boolean = false,
) {
    val incomes = left.mapValues { (month, incomes) ->
        val brought = plans.unpaidIn(month)
        when {
            brought == 0.0 -> emptyList()
            whole -> incomes.filterNot { it.ended }
            else -> listOfNotNull(incomes.minByOrNull { abs(it.amount - brought) })
        }
    }.filterValues { it.isNotEmpty() }
    private val planned = median(incomes.keys.map(plans::unpaidIn)) ?: 0.0
    private val entered = median(incomes.values.map { it.total() }) ?: 0.0

    // In the median month, what the plans bring as a share of these incomes, and how far apart the two are.
    val share = planned / entered
    val apart = abs(planned - entered)

    // Of what was entered by hand in a [past] month, what still comes in beside the plans that have started by the
    // month [until]: what those don't bring of it, and nothing once all of them have.
    fun leftIn(past: YearMonth, until: YearMonth): Double {
        val started = plans.filter { it.from <= until }
        if (started.size == plans.size) return 0.0
        return (incomes[past].orEmpty().byHand() - started.unpaidIn(past)).coerceAtLeast(0.0)
    }
}

// What a plan brings each time, as many times as it comes in an ordinary month: once when it's every other month,
// and none when it's less often, as a year's interest.
private fun RepeatingIncome.payments(): List<RepeatingIncome> =
    List(times.roundToInt()) { copy(aMonth = aMonth / times) }

// What the plans' payments would have brought in a past [month], but for those their plans paid in it: one that
// comes less than once a month is paid for the month after too.
private fun List<RepeatingIncome>.unpaidIn(month: YearMonth): Double = filter {
    month !in it.paidIn && (it.times >= 1 || month.minusMonths(1) !in it.paidIn)
}.sumOf { it.aMonth }

private fun List<PastIncome>.total(): Double = sumOf { it.amount }

private fun List<PastIncome>.byHand(): Double = filterNot { it.ended }.total()

/**
 * What the rest of the current month likely adds to the savings, the month [expected] as the past
 * has it, with the planned payments still due: the usual pay not yet come by [incomeSoFar], the money
 * in but for what repeating planned payments brought, and the everyday spending not yet made by
 * [everydaySoFar], with those planned payments. What cards charge counts only against what they
 * usually charge, [cardSoFar] of the spending so far; the rest against the rest. Each part spends no
 * less than past months still spent after today, [rests]. What's [known] counts as come in or spent
 * already; its cash isn't in this.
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
    val payToCome = stillToCome(expected.income - incomeSoFar, known.income - known.repeating)
    return payToCome + expected.plannedIncome - otherToCome - cardToCome - expected.planned
}

// This month ahead with what's [known] of it, as the rest of the current month counts it with nothing so far.
private fun UsualMonth.withKnown(known: KnownMonth?): UsualMonth {
    if (known == null) return this
    val charged = maxOf(card, known.card)
    return copy(
        income = maxOf(income + known.repeating, known.income),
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
    share <= LowPressureShare -> Pressure.Low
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

// What plans bring as a share of the income they are: near to it, with a raise or as pay every two weeks; the same,
// when it's made of parts; and of all that was entered by hand, less than twice as much, as another pay would be.
private val Near = 0.75..1 / 0.75
private val Same = 0.95..1.05
private val NearOrMore = 0.75..<2.0

/** The most of a month's money in that goes out at a low pressure: a fifth of it is left. */
const val LowPressureShare = 0.8
private const val WholeShare = 1.0
