package com.nivy.wallet.domain.pure.simulator

import com.nivy.wallet.domain.pure.simulator.SimulatorSample.Car
import io.kotest.assertions.withClue
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test
import kotlin.math.pow

/** A financing's numbers, as an offer states them and as the simulator works them out. */
class FinancingTest {
    @Test
    fun `the payment comes from the TAN, a twelfth of it a month, rounded to the cent`() {
        // given 11,000 borrowed for a 15,900 car, over 60 months at 6.45%

        // then the payment, and what leaves each month with its 3.50 cost
        Car.borrowed shouldBe (11_000.0 plusOrMinus Cent)
        Car.payment shouldBe 214.97
        Car.monthly shouldBe 218.47
    }

    @Test
    fun `the totals are the interest, the costs, and what's paid in all`() {
        // the payments pay back 1,898.20 more than borrowed; 316.00 at the start and 3.50 a payment
        Car.interest shouldBe (1_898.20 plusOrMinus Cent)
        Car.costs shouldBe (526.0 plusOrMinus Cent)
        Car.total shouldBe (13_424.20 plusOrMinus Cent)
    }

    @Test
    fun `the TAEG counts every cost, so it's above the TAN`() {
        Car.effectiveRate.shouldNotBeNull() shouldBe (0.086861 plusOrMinus Rate)
    }

    @Test
    fun `without costs, the TAEG is the TAN compounded monthly`() {
        // given
        val plain = Car.copy(startCosts = 0.0, paymentCost = 0.0)

        // then
        plain.effectiveRate.shouldNotBeNull() shouldBe ((1 + 0.0645 / 12).pow(12) - 1 plusOrMinus Rate)
    }

    @Test
    fun `a final payment, a month after the last, lowers the monthly ones`() {
        // given 35 payments, then 6,500 in the 36th month
        val withFinal = Car.copy(payments = 35, finalPayment = 6_500.0)

        // then
        withFinal.payment shouldBe 177.23
        withFinal.monthly shouldBe 180.73
        withFinal.interest shouldBe (1_703.05 plusOrMinus Cent)
        withFinal.costs shouldBe (438.50 plusOrMinus Cent)
        withFinal.total shouldBe (13_141.55 plusOrMinus Cent)
        withFinal.effectiveRate.shouldNotBeNull() shouldBe (0.085701 plusOrMinus Rate)
    }

    @Test
    fun `at no interest the amount is split evenly, and a cost for each payment still makes a TAEG`() {
        // given a phone in 10 payments at 0%, 1.50 for each
        val phone = Financing(price = 1_200.0, downPayment = 0.0, payments = 10, rate = 0.0, paymentCost = 1.5)

        // then
        phone.payment shouldBe 120.0
        phone.interest shouldBe (0.0 plusOrMinus Cent)
        phone.effectiveRate.shouldNotBeNull() shouldBe (0.027522 plusOrMinus Rate)
        phone.copy(paymentCost = 0.0).effectiveRate.shouldNotBeNull() shouldBe (0.0 plusOrMinus Rate)
    }

    @Test
    fun `an interest-free loan's TAEG is 0, whatever its payment rounds to`() {
        // given 100 in 3 and 700 in 12, whose payments come to some cents less, and 200 in 3, to one more
        listOf(100.0 to 3, 700.0 to 12, 200.0 to 3).forEach { (price, payments) ->
            val phone = Financing(price = price, downPayment = 0.0, payments = payments, rate = 0.0)

            // then
            withClue("$price in $payments") { phone.effectiveRate shouldBe 0.0 }
        }
    }

    @Test(timeout = 5_000)
    fun `a loan's TAEG is there at once, even with millions typed for its payments`() {
        // given the car, whose payments then only pay the interest
        val slip = Car.copy(payments = 3_000_000)

        // then 11,000 less the 316 of costs at the start is worth those payments for good
        slip.effectiveRate.shouldNotBeNull() shouldBe ((1 + slip.monthly / 10_684).pow(12) - 1 plusOrMinus Rate)
    }

    @Test
    fun `the largest price for a monthly payment is the one that leaves it each month`() {
        // given the car, with a final payment, and at no interest without costs
        val loans = listOf(
            Car,
            Car.copy(payments = 35, finalPayment = 6_500.0),
            Car.copy(rate = 0.0, paymentCost = 0.0),
        )

        loans.forEach { loan ->
            listOf(loan.monthly, loan.monthly + 0.004, 513.57, 1_000.009).forEach { most ->
                // when
                val price = loan.largestPriceFor(most).shouldNotBeNull()

                // then, to the cent a payment is rounded to
                loan.copy(price = price).monthly shouldBe (most plusOrMinus Cent)
            }
        }
        // The car's own price for its own payment, to half a cent in each of the 60; 31,000 is 513.57 a month
        Car.largestPriceFor(Car.monthly).shouldNotBeNull() shouldBe (Car.price plusOrMinus 60 * Cent)
        Car.copy(price = 31_000.0).monthly shouldBe 513.57
    }

    @Test
    fun `no price fits a monthly payment under what leaves at the down payment's`() {
        // At its down payment nothing's borrowed: what leaves each month is the payment's cost, 3.50
        Car.largestPriceFor(3.49).shouldBeNull()
        Car.largestPriceFor(3.5) shouldBe (4_900.0 plusOrMinus Cent)
    }

    @Test
    fun `the TAN is worked back from the payment an offer states`() {
        nominalRate(borrowed = 11_000.0, payments = 60, payment = 214.97)
            .shouldNotBeNull() shouldBe (0.0645 plusOrMinus 0.0001)
        nominalRate(borrowed = 11_000.0, payments = 35, payment = 177.23, finalPayment = 6_500.0)
            .shouldNotBeNull() shouldBe (0.0645 plusOrMinus 0.0001)
    }

    @Test
    fun `a loan at no interest has a TAN of exactly 0, whatever its payment rounds to`() {
        // given 1,200 in 12, a payment rounded down, one rounded up, and 86.825, between two cents
        listOf(1_200.0 to 12, 100.0 to 3, 200.0 to 3, 3_473.0 to 40).forEach { (price, payments) ->
            val phone = Financing(price = price, downPayment = 0.0, payments = payments, rate = 0.0)

            // when
            val rate = nominalRate(borrowed = price, payments = payments, payment = phone.payment)

            // then
            withClue("$price in $payments") { rate shouldBe 0.0 }
        }
        nominalRate(borrowed = 1_200.0, payments = 10, payment = 70.0, finalPayment = 500.0) shouldBe 0.0
    }

    @Test
    fun `a rate too small to change a cent leaves the loan as it is at 0 percent`() {
        // given the rate that a loan at 0% entered by its payment was saved with before
        val phone = Financing(price = 1_200.0, downPayment = 0.0, payments = 12, rate = 0.0)
        val saved = phone.copy(rate = 4.7e-30)

        // then
        saved.payment shouldBe 100.0
        saved.largestPriceFor(150.0) shouldBe phone.largestPriceFor(150.0)
        saved.copy(finalPayment = 600.0).payment shouldBe 50.0
    }

    @Test
    fun `payments that don't pay back what's borrowed have no rate`() {
        nominalRate(borrowed = 1_200.0, payments = 10, payment = 100.0).shouldBeNull()
    }

    @Test
    fun `at the TAEG, the payments discounted are worth what was received, as the EU's formula has it`() {
        // given 1,000 in 12 payments of 90, whose cost is all they pay back over the 1,000; then the car, 316 of
        // costs taken off its 11,000, with a final payment too
        val loan = Financing(price = 1_000.0, downPayment = 0.0, payments = 12, rate = 0.0, paymentCost = 90 - 83.33)
        val withFinal = Car.copy(payments = 35, finalPayment = 6_500.0)

        // then
        loan.effectiveRate.shouldNotBeNull() shouldBe (0.154489 plusOrMinus Rate)
        worth(loan, List(12) { 90.0 }) shouldBe (1_000.0 plusOrMinus 1e-6)
        worth(Car, List(60) { 218.47 }) shouldBe (10_684.0 plusOrMinus 1e-6)
        worth(withFinal, List(35) { 180.73 } + 6_500.0) shouldBe (10_684.0 plusOrMinus 1e-6)
    }

    @Test
    fun `a loan whose costs at the start take all that's borrowed has no TAEG`() {
        Car.copy(startCosts = 11_000.0).effectiveRate.shouldBeNull()
    }

    // What [flows], one a month from the first after the loan, are worth at the start at the [loan]'s TAEG.
    private fun worth(loan: Financing, flows: List<Double>): Double {
        val rate = loan.effectiveRate.shouldNotBeNull()
        return flows.withIndex().sumOf { (index, amount) -> amount / (1 + rate).pow((index + 1) / 12.0) }
    }

    private companion object {
        const val Cent = 0.005
        const val Rate = 0.000_001
    }
}
