package com.nivy.wallet.domain.pure.simulator

import com.nivy.wallet.domain.pure.simulator.SimulatorSample.FirstCar
import com.nivy.wallet.domain.pure.simulator.SimulatorSample.Past
import com.nivy.wallet.domain.pure.simulator.SimulatorSample.Planned
import com.nivy.wallet.domain.pure.simulator.SimulatorSample.YearMonths
import com.nivy.wallet.domain.pure.spending.Flow
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** The months ahead as the past has them, with a simulation, and how much of each goes out. */
class MonthsTest {
    @Test
    fun `a past month counts the money in and the purchases made by choice, not planned payments or loans`() {
        // given a month's salary, a planned rent, groceries and a loan given back
        val days = (1..30).map { LocalDate.of(2026, 11, it) }
        val flows = listOf(
            flow(day = 27, amount = 1_980.0, income = true),
            flow(day = 1, amount = 600.0, recurring = true),
            flow(day = 5, amount = 80.0),
            flow(day = 10, amount = 200.0, purchase = false),
            // In the month after.
            flow(day = 3, amount = 50.0, month = 12),
        )

        // when
        val past = pastMonths(flows, listOf(YearMonth.of(2026, 11) to days)).single()

        // then
        past.income shouldBe 1_980.0
        past.everyday shouldBe 80.0
    }

    @Test
    fun `a month ahead is like the same month last year, December's extra pay and August's holidays too`() {
        // when
        val usual = usualMonths(Past, YearMonths, Planned).shouldNotBeNull()

        // then
        usual.first().month shouldBe YearMonth.of(2026, 12)
        usual.first().moneyIn shouldBe 3_960.0
        usual.first().spending shouldBe 1_830.0
        usual.first().from shouldBe YearMonth.of(2025, 12)
        usual.single { it.month == YearMonth.of(2027, 8) }.spending shouldBe 2_100.0
        usual.single { it.month == YearMonth.of(2027, 4) }.spending shouldBe 1_480.0
    }

    @Test
    fun `a month the past doesn't have is like its median month`() {
        // given only September to November
        val autumn = Past.takeLast(3)

        // when
        val december = usualMonths(autumn, listOf(YearMonth.of(2026, 12)), Planned).shouldNotBeNull().single()

        // then
        december.income shouldBe 1_980.0
        december.everyday shouldBe 720.0
        december.from.shouldBeNull()
    }

    @Test
    fun `with fewer than three months of the past, there's nothing to go by`() {
        usualMonths(Past.takeLast(2), YearMonths, Planned).shouldBeNull()
    }

    @Test
    fun `the rest of the month counts what hasn't come in or gone out yet`() {
        // given November as the past has it, its rent still due
        val november = UsualMonth(YearMonth.of(2026, 11), 1_980.0, 0.0, planned = 600.0, everyday = 720.0, from = null)

        // then: before payday, the pay is to come; after it, nothing more; spent past the usual, nothing more
        restOfMonth(november, incomeSoFar = 0.0, everydaySoFar = 300.0) shouldBe
            (1_980.0 - 420.0 - 600.0 plusOrMinus Cent)
        restOfMonth(november, incomeSoFar = 1_980.0, everydaySoFar = 300.0) shouldBe (-420.0 - 600.0 plusOrMinus Cent)
        restOfMonth(november, incomeSoFar = 1_980.0, everydaySoFar = 900.0) shouldBe (-600.0 plusOrMinus Cent)
    }

    @Test
    fun `a fifth left is low pressure, less is moderate, more out than in is high`() {
        pressureOf(0.5) shouldBe Pressure.Low
        pressureOf(0.8) shouldBe Pressure.Low
        pressureOf(0.81) shouldBe Pressure.Moderate
        pressureOf(1.0) shouldBe Pressure.Moderate
        pressureOf(1.01) shouldBe Pressure.High
    }

    @Test
    fun `the first car's months are low in December, high in March and August, moderate the others`() {
        // when
        val months = simulate(usualMonths(Past, YearMonths, Planned).shouldNotBeNull(), FirstCar)

        // then
        months shouldHaveSize 12
        val byMonth = months.associateBy { it.month.monthValue }
        byMonth.getValue(12).pressure shouldBe Pressure.Low
        byMonth.getValue(3).spent shouldBe (5_756.0 plusOrMinus Cent)
        byMonth.getValue(3).pressure shouldBe Pressure.High
        byMonth.getValue(4).share shouldBe (1_758.47 / 1_980.0 plusOrMinus 1e-9)
        byMonth.getValue(4).shareBefore shouldBe (1_480.0 / 1_980.0 plusOrMinus 1e-9)
        byMonth.getValue(4).pressure shouldBe Pressure.Moderate
        byMonth.getValue(4).change shouldBe (221.53 plusOrMinus Cent)
        byMonth.getValue(4).changeBefore shouldBe (500.0 plusOrMinus Cent)
        byMonth.getValue(8).pressure shouldBe Pressure.High
    }

    @Test
    fun `money in from a simulation lowers the month's share`() {
        // given the old car sold in March for 2,500
        val months = simulate(
            usualMonths(Past, YearMonths, Planned).shouldNotBeNull(),
            FirstCar + WhatIf.Once(amount = 2_500.0, month = YearMonth.of(2027, 3), income = true),
        )

        // then
        val march = months.single { it.month.monthValue == 3 }
        march.received shouldBe 2_500.0
        march.share shouldBe ((1_480.0 + 5_756.0) / (1_980.0 + 2_500.0) plusOrMinus 1e-9)
    }

    @Test
    fun `nothing coming in is all of it going out, and a month with nothing at all is low`() {
        // given
        val empty = UsualMonth(YearMonth.of(2027, 1), 0.0, 0.0, planned = 0.0, everyday = 0.0, from = null)

        // then
        SimulatedMonth(empty, spent = 10.0, received = 0.0).pressure shouldBe Pressure.High
        SimulatedMonth(empty, spent = 0.0, received = 0.0).pressure shouldBe Pressure.Low
    }

    @Test
    fun `most months are the middle one, the earliest of its kind`() {
        // when
        val most = mostMonths(simulate(usualMonths(Past, YearMonths, Planned).shouldNotBeNull(), FirstCar))
            .shouldNotBeNull()

        // then April, the first with the car's payment, and 75% before
        most.month.month shouldBe YearMonth.of(2027, 4)
        most.shareBefore shouldBe (1_480.0 / 1_980.0 plusOrMinus 1e-9)
        mostMonths(emptyList()).shouldBeNull()
    }

    private companion object {
        const val Cent = 0.005

        fun flow(
            day: Int,
            amount: Double,
            income: Boolean = false,
            recurring: Boolean = false,
            purchase: Boolean = !income,
            month: Int = 11,
        ) = Flow(
            amount = amount,
            income = income,
            day = LocalDate.of(2026, month, day),
            made = LocalDate.of(2026, month, day).atTime(12, 0),
            title = null,
            category = null,
            account = null,
            recurring = recurring,
            purchase = purchase,
        )
    }
}
