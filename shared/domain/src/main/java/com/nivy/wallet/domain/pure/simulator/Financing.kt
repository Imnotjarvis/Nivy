package com.nivy.wallet.domain.pure.simulator

import com.nivy.wallet.utils.HalfCent
import kotlin.math.expm1
import kotlin.math.floor
import kotlin.math.ln1p
import kotlin.math.pow
import kotlin.math.round

/**
 * Something bought with a loan paid back month by month, as an offer states it: its [price], the
 * [downPayment] made at the start, [payments] monthly payments, one or more, at the nominal yearly
 * [rate] (the TAN, 0.0645 for 6.45%), the [startCosts] paid at the start (setup, stamp duty), a
 * [paymentCost] with each payment, and a [finalPayment] a month after the last one (a maxi rata),
 * or none.
 *
 * The payments are level, as in the French amortization Italian loans use: each month, a twelfth
 * of the rate on what's still owed, and the rest of the payment paying it back.
 */
data class Financing(
    val price: Double,
    val downPayment: Double,
    val payments: Int,
    val rate: Double,
    val startCosts: Double = 0.0,
    val paymentCost: Double = 0.0,
    val finalPayment: Double = 0.0,
) {
    /** What's borrowed: the price less the down payment. */
    val borrowed: Double get() = price - downPayment

    /** Each monthly payment, its cost apart, rounded to the cent as an offer states it. */
    val payment: Double get() = cents(levelPayment(borrowed, payments, rate / MonthsPerYear, finalPayment))

    /** What leaves each month: the payment and its cost. */
    val monthly: Double get() = cents(payment + paymentCost)

    /** What the payments and the final payment pay back over what's borrowed. */
    val interest: Double get() = payment * payments + finalPayment - borrowed

    /** The costs at the start, and those of each payment. */
    val costs: Double get() = startCosts + paymentCost * payments

    /** What's paid for the loan in all: each payment with its cost, the final payment and the start costs. */
    val total: Double get() = monthly * payments + finalPayment + startCosts

    /**
     * The effective yearly rate, the TAEG (the EU's annual percentage rate of charge): what's
     * borrowed less the start costs, against each payment with its cost and the final payment.
     */
    val effectiveRate: Double?
        get() = effectiveRate(
            received = borrowed - startCosts,
            flows = (1..payments).map { it to monthly } +
                listOfNotNull((payments + 1 to finalPayment).takeIf { finalPayment > 0 }),
        )

    /**
     * The largest price, in whole cents, at which what leaves each month ([monthly]) is [most] at
     * most, a finite amount, the rest of the loan as it is: worked back from the payment, then
     * stepped to the cent. Null when even a price of the down payment leaves more.
     */
    fun largestPriceFor(most: Double): Double? {
        if (copy(price = downPayment).monthly > most) return null
        require(most.isFinite()) { "No largest price for $most a month" }
        // A payment rounds to the cents of [most] up to half a cent over them.
        val payment = floor(most * CentsPerUnit) / CentsPerUnit - paymentCost + HalfCent
        val owed = owedFor(payment, payments, rate / MonthsPerYear, finalPayment)
        var cents = floor((downPayment + owed).coerceAtLeast(downPayment) * CentsPerUnit).toLong()
        while (copy(price = cents.toDouble() / CentsPerUnit).monthly > most) cents--
        while (copy(price = (cents + 1).toDouble() / CentsPerUnit).monthly <= most) cents++
        return (cents.toDouble() / CentsPerUnit).coerceAtLeast(downPayment)
    }
}

/**
 * The nominal yearly rate (the TAN) at which [payments] monthly payments of [payment], its cost
 * apart, and a [finalPayment] a month after the last pay back [borrowed]; null when they don't,
 * even at 0%, or pay back more than any rate asks. Payments rounded to the cent, as offers state them,
 * count as paying back, and one that's the loan's at 0%, to the cent, has a rate of 0, not the tiny one
 * the search would end on.
 */
fun nominalRate(borrowed: Double, payments: Int, payment: Double, finalPayment: Double = 0.0): Double? {
    fun payingBack(monthly: Double) = levelPayment(borrowed, payments, monthly, finalPayment)
    return when {
        cents(payingBack(0.0)) == cents(payment) -> 0.0
        payingBack(0.0) > payment + HalfCent || payingBack(MaxMonthlyRate) < payment -> null
        else -> {
            var low = 0.0
            var high = MaxMonthlyRate
            repeat(Steps) {
                val middle = (low + high) / 2
                if (payingBack(middle) < payment) low = middle else high = middle
            }
            (low + high) / 2 * MonthsPerYear
        }
    }
}

/**
 * The effective yearly rate at which [flows], amounts each paid that many months after what was
 * [received], are worth what was received: each discounted by (1 + rate) to the power of its
 * months over 12, as Annex I of the EU's consumer credit directive has it. Null without any flow,
 * or when no rate makes them worth it.
 */
fun effectiveRate(received: Double, flows: List<Pair<Int, Double>>): Double? {
    fun worth(monthly: Double) = flows.sumOf { (month, amount) -> amount * (1 + monthly).pow(-month) }
    if (flows.isEmpty() || worth(MinMonthlyRate) < received || worth(MaxMonthlyRate) > received) return null
    var low = MinMonthlyRate
    var high = MaxMonthlyRate
    repeat(Steps) {
        val middle = (low + high) / 2
        if (worth(middle) > received) low = middle else high = middle
    }
    return (1 + (low + high) / 2).pow(MonthsPerYear) - 1
}

// The level payment that pays back [owed] in [payments] months at [monthly] a month on what's still
// owed, but for [finalPayment], paid a month after the last.
private fun levelPayment(owed: Double, payments: Int, monthly: Double, finalPayment: Double): Double {
    if (monthly == 0.0) return (owed - finalPayment) / payments
    val left = owed - finalPayment * (1 + monthly).pow(-(payments + 1))
    return left * monthly / discounted(monthly, payments)
}

// What a level [payment] pays back in [payments] months at [monthly] a month on what's still owed,
// with [finalPayment] a month after the last: the other way round from levelPayment.
private fun owedFor(payment: Double, payments: Int, monthly: Double, finalPayment: Double): Double {
    if (monthly == 0.0) return payment * payments + finalPayment
    val left = payment * discounted(monthly, payments) / monthly
    return left + finalPayment * (1 + monthly).pow(-(payments + 1))
}

// 1 - (1 + monthly) to the power of -payments, worked out so that a rate too small to change 1 when
// added to it doesn't come to nothing, which the payment would then be divided by.
private fun discounted(monthly: Double, payments: Int): Double = -expm1(-payments * ln1p(monthly))

private fun cents(amount: Double): Double = round(amount * CentsPerUnit) / CentsPerUnit

private const val MonthsPerYear = 12
private const val CentsPerUnit = 100

// The monthly rates the searches look between, and how many halvings they take: far finer than a
// cent on any amount.
private const val MinMonthlyRate = -0.5
private const val MaxMonthlyRate = 1.0
private const val Steps = 100
