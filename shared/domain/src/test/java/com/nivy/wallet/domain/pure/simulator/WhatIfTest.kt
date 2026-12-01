package com.nivy.wallet.domain.pure.simulator

import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.YearMonth

/** The months an expense or an income of a simulation falls in. */
class WhatIfTest {
    @Test
    fun `once falls in its month only, and money in is received, not spent`() {
        // given
        val tyres = WhatIf.Once(amount = 420.0, month = November2027)
        val sale = WhatIf.Once(amount = 2_500.0, month = November2027, income = true)

        // then
        tyres.spentIn(November2027) shouldBe 420.0
        tyres.spentIn(November2027.plusMonths(1)) shouldBe 0.0
        tyres.receivedIn(November2027) shouldBe 0.0
        sale.receivedIn(November2027) shouldBe 2_500.0
        sale.spentIn(November2027) shouldBe 0.0
    }

    @Test
    fun `a repeating one falls every so many months from its first, up to its end`() {
        // given a yearly insurance from March 2027 to the end of 2028, and fuel every month
        val insurance = WhatIf.Repeating(amount = 480.0, months = 12, from = March2027, until = YearMonth.of(2028, 12))
        val fuel = WhatIf.Repeating(amount = 60.0, months = 1, from = March2027)

        // then
        insurance.spentIn(March2027.minusMonths(12)) shouldBe 0.0
        insurance.spentIn(March2027) shouldBe 480.0
        insurance.spentIn(March2027.plusMonths(1)) shouldBe 0.0
        insurance.spentIn(March2027.plusMonths(12)) shouldBe 480.0
        insurance.spentIn(March2027.plusMonths(24)) shouldBe 0.0
        fuel.spentIn(March2027.minusMonths(1)) shouldBe 0.0
        fuel.spentIn(March2027) shouldBe 60.0
        fuel.spentIn(March2027.plusMonths(40)) shouldBe 60.0
    }

    @Test
    fun `a financing takes its down payment and costs first, then its payments, then the final one`() {
        // given a car bought in March 2027
        val car = WhatIf.Financed(financing = Car, start = March2027)
        val withFinal = WhatIf.Financed(financing = Car.copy(payments = 35, finalPayment = 6_500.0), start = March2027)

        // then
        car.spentIn(March2027.minusMonths(1)) shouldBe 0.0
        car.spentIn(March2027) shouldBe (5_216.0 plusOrMinus 0.005)
        car.spentIn(March2027.plusMonths(1)) shouldBe 218.47
        car.spentIn(March2027.plusMonths(60)) shouldBe 218.47
        car.spentIn(March2027.plusMonths(61)) shouldBe 0.0
        withFinal.spentIn(March2027.plusMonths(35)) shouldBe 180.73
        withFinal.spentIn(March2027.plusMonths(36)) shouldBe 6_500.0
        withFinal.spentIn(March2027.plusMonths(37)) shouldBe 0.0
        car.receivedIn(March2027) shouldBe 0.0
    }

    private companion object {
        val March2027: YearMonth = YearMonth.of(2027, 3)
        val November2027: YearMonth = YearMonth.of(2027, 11)
        val Car = Financing(
            price = 15_900.0,
            downPayment = 4_900.0,
            payments = 60,
            rate = 0.0645,
            startCosts = 316.0,
            paymentCost = 3.5,
        )
    }
}
