package com.nivy.wallet.domain.pure.simulator

import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.YearMonth
import kotlin.random.Random

/** The savings ahead with a simulation, their likely range, and their lowest. */
class SavingsTest {
    @Test
    fun `months as steady as the past add up exactly, with and without the simulation`() {
        // given three months: the first saves 100, the second spends 500 more than comes in
        val months = listOf(month(1, change = 100.0), month(2, change = -500.0), month(3, change = 100.0))

        // when
        val savings = savingsAhead(start = 1_000.0, months = months, past = Steady, random = Random(1))
            .shouldNotBeNull()

        // then
        savings.with.map { it.likely } shouldBe listOf(1_100.0, 600.0, 700.0)
        savings.with.map { it.low } shouldBe listOf(1_100.0, 600.0, 700.0)
        savings.without shouldBe listOf(1_100.0, 1_200.0, 1_300.0)
        savings.lowest shouldBe LowestSavings(YearMonth.of(2027, 2), likely = 600.0, low = 600.0)
        savings.backBy.shouldBeNull()
    }

    @Test
    fun `back by the first month after the lowest that's back to the start`() {
        // given
        val months = listOf(
            month(1, change = -500.0),
            month(2, change = 300.0, before = 300.0),
            month(3, change = 300.0, before = 300.0),
        )

        // when
        val savings = savingsAhead(start = 1_000.0, months = months, past = Steady, random = Random(2))
            .shouldNotBeNull()

        // then
        savings.lowest.month shouldBe YearMonth.of(2027, 1)
        savings.backBy shouldBe YearMonth.of(2027, 3)
    }

    @Test
    fun `a past that varied spreads the savings ahead, and a busier run goes lower`() {
        // given months that each save 200, and a past whose everyday spending went from 500 to 1,100
        val months = (1..12).map { month(it, change = 200.0) }
        val varied = (1..12).map { PastMonth(YearMonth.of(2026, it), income = 2_000.0, everyday = 450.0 + 50.0 * it) }

        // when
        val savings = savingsAhead(start = 1_000.0, months = months, past = varied, random = Random(3))
            .shouldNotBeNull()

        // then each month's band holds its likely value, the last spread widest
        savings.with.forEach { band ->
            band.low shouldBeLessThan band.likely
            band.likely shouldBeLessThan band.high
        }
        val first = savings.with.first()
        val last = savings.with.last()
        (first.high - first.low) shouldBeLessThan (last.high - last.low)
        savings.lowest.low shouldBeLessThan savings.lowest.likely
    }

    @Test
    fun `the first car's savings are lowest in March 2027, likely where its months add up to`() {
        // given the sample year with the first car
        val usual = usualMonths(SimulatorSample.Past, SimulatorSample.YearMonths, SimulatorSample.Planned)
        val months = simulate(usual.shouldNotBeNull(), SimulatorSample.FirstCar)

        // when
        val savings = savingsAhead(SimulatorSample.Savings, months, SimulatorSample.Past, Random(7)).shouldNotBeNull()

        // then: 10,239.55 after December's extra pay, 5,983.55 after March's down payment
        savings.lowest.month shouldBe YearMonth.of(2027, 3)
        savings.lowest.likely shouldBe (5_983.55 plusOrMinus Likely)
        savings.lowest.low shouldBeLessThan savings.lowest.likely
        savings.with.first().likely shouldBe (10_239.55 plusOrMinus Likely)
        savings.without.last() shouldBe (15_119.55 plusOrMinus 0.01)
    }

    @Test
    fun `the same seed runs the same`() {
        val months = (1..6).map { month(it, change = 100.0 * it - 300.0) }
        val varied = (1..12).map { PastMonth(YearMonth.of(2026, it), income = 2_000.0, everyday = 400.0 + 37.0 * it) }

        savingsAhead(1_000.0, months, varied, Random(4)) shouldBe savingsAhead(1_000.0, months, varied, Random(4))
    }

    @Test
    fun `no months, no savings ahead`() {
        savingsAhead(start = 1_000.0, months = emptyList(), past = Steady, random = Random(5)).shouldBeNull()
    }

    @Test
    fun `the savings ahead follow each month's change`() {
        // given a month saving 300 and one spending 300 more than comes in, without a simulation
        val months = listOf(month(1, change = 300.0, before = 300.0), month(2, change = -300.0, before = -300.0))

        // when
        val savings = savingsAhead(start = 0.0, months = months, past = Steady, random = Random(6)).shouldNotBeNull()

        // then
        savings.with.last().likely shouldBe (0.0 plusOrMinus 1e-9)
        savings.without.last() shouldBe (0.0 plusOrMinus 1e-9)
    }

    private companion object {
        // How far the likely savings may sit from where the months add up to: the runs' middle.
        const val Likely = 100.0

        // A year of everyday spending of 700 every month.
        val Steady = (1..12).map { PastMonth(YearMonth.of(2026, it), income = 2_000.0, everyday = 700.0) }

        // A month of 2027 that saves [before] without the simulation, and [change] with it.
        fun month(number: Int, change: Double, before: Double = 100.0): SimulatedMonth {
            val usual = UsualMonth(
                month = YearMonth.of(2027, number),
                income = 2_000.0,
                plannedIncome = 0.0,
                planned = 0.0,
                everyday = 2_000.0 - before,
                from = null,
            )
            return SimulatedMonth(usual, spent = before - change, received = 0.0)
        }
    }
}
