package com.nivy.wallet.domain.pure.simulator

import com.nivy.wallet.utils.HalfCent
import kotlin.math.expm1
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
     * The effective yearly rate, the TAEG: the one at which each payment with its cost, and the final
     * payment, are worth what's borrowed less the start costs, each discounted by (1 + rate) to the
     * power of its months over 12, as Annex I of the EU's consumer credit directive has it. So it's the
     * nominal rate of those payments, compounded each month. Null when there's none, as with costs of
     * all that's borrowed.
     */
    val effectiveRate: Double?
        get() = nominalRate(borrowed - startCosts, payments, monthly, finalPayment)
            ?.let { (1 + it / MonthsPerYear).pow(MonthsPerYear) - 1 }

    /**
     * The largest price whose payments, each with its cost, are [most] a month at the most, before
     * they're rounded to the cent, the rest of the loan as it is. Null when even a price of the down
     * payment leaves more.
     */
    fun largestPriceFor(most: Double): Double? =
        owedFor(most - paymentCost, payments, rate / MonthsPerYear, finalPayment)
            .takeIf { it >= 0 }?.let { downPayment + it }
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

// The highest monthly rate the search looks up to, and how many halvings it takes: far finer than a
// cent on any amount.
private const val MaxMonthlyRate = 1.0
private const val Steps = 100
