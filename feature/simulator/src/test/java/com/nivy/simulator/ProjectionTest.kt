package com.nivy.simulator

import com.nivy.data.model.SimulationItemKind
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.simulator.item.ItemDraft
import com.nivy.simulator.item.ItemType
import com.nivy.simulator.item.preview
import com.nivy.wallet.domain.pure.simulator.Pressure
import com.nivy.wallet.domain.pure.simulator.WhatIf
import com.nivy.wallet.domain.pure.simulator.savingsAhead
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.YearMonth
import kotlin.random.Random

class ProjectionTest {
    private val plans = SimulatorSample.Items.map { PlanItem(it, if (it.on) whatIf(it.kind, 1.0) else null) }

    @Test
    fun `an item's amounts come in the base currency`() {
        val tyres = SimulationItemKind.Once(PositiveDouble.unsafe(100.0), YearMonth.of(2027, 3), income = false)
        val insurance = SimulationItemKind.Repeating(
            amount = PositiveDouble.unsafe(200.0),
            months = PositiveInt.unsafe(12),
            from = YearMonth.of(2027, 3),
            until = null,
            income = true,
        )

        whatIf(tyres, factor = 0.9) shouldBe WhatIf.Once(90.0, YearMonth.of(2027, 3))
        whatIf(insurance, factor = 0.5) shouldBe WhatIf.Repeating(100.0, 12, YearMonth.of(2027, 3), income = true)
        (whatIf(SimulatorSample.Loan, factor = 2.0) as WhatIf.Financed).financing.price shouldBe 31_800.0
    }

    @Test
    fun `the projection covers the range's months, with the items switched on`() {
        val plan = plans.mapNotNull { it.whatIf }

        val year = project(SimulatorSample.Ahead, plan, SimulatorRange.OneYear, Random(1)).shouldNotBeNull()
        val five = project(SimulatorSample.Ahead, plan, SimulatorRange.FiveYears, Random(1)).shouldNotBeNull()

        year.months.size shouldBe 12
        five.months.size shouldBe 60
        // March 2027: the down payment and its costs, the insurance and fuel
        year.months[3].spent shouldBe (4_900.0 + 316.0 + 480.0 + 60.0 plusOrMinus 0.001)
        // Most months: the payment with its cost and fuel, out of 1,980
        year.most.month.share shouldBe ((1_480.0 + 218.47 + 60.0) / 1_980.0 plusOrMinus 0.0001)
        year.most.shareBefore shouldBe (1_480.0 / 1_980.0 plusOrMinus 0.0001)
    }

    @Test
    fun `a projection carries the range it was worked out over`() {
        val plan = plans.mapNotNull { it.whatIf }

        val two = project(SimulatorSample.Ahead, plan, SimulatorRange.TwoYears, Random(1)).shouldNotBeNull()

        two.range shouldBe SimulatorRange.TwoYears
    }

    @Test
    fun `the expense explored is the largest one-off expense switched on within the range`() {
        // given a laptop in June 2027, a phone before it, and larger amounts that don't count
        val laptop = WhatIf.Once(1_400.0, YearMonth.of(2027, 6))
        val plan = listOf(
            WhatIf.Once(400.0, YearMonth.of(2027, 3)),
            laptop,
            WhatIf.Once(5_000.0, YearMonth.of(2027, 4), income = true),
            WhatIf.Once(9_000.0, YearMonth.of(2027, 12)),
            WhatIf.Repeating(3_000.0, 12, YearMonth.of(2027, 2)),
            whatIf(SimulatorSample.Loan, factor = 1.0),
        )

        // when
        val projection = project(SimulatorSample.Ahead, plan, SimulatorRange.OneYear, Random(1)).shouldNotBeNull()

        // then June 2027 is the seventh month from December 2026, its lows those of the savings' runs
        val oneOff = projection.oneOff.shouldNotBeNull()
        oneOff.once shouldBe laptop
        oneOff.month shouldBe 6
        val ahead = SimulatorSample.Ahead
        oneOff.lows shouldBe savingsAhead(ahead.start, projection.months, ahead.past, Random(1), expense = 6)?.lows
        projection.savings.copy(lows = null) shouldBe
            savingsAhead(ahead.start, projection.months, ahead.past, Random(1))
    }

    @Test
    fun `no expense to explore without a one-off expense switched on within the range`() {
        // an income, an expense after the range, a repeating one and a financed one
        val plan = listOf(
            WhatIf.Once(5_000.0, YearMonth.of(2027, 4), income = true),
            WhatIf.Once(9_000.0, YearMonth.of(2027, 12)),
            WhatIf.Repeating(3_000.0, 12, YearMonth.of(2027, 2)),
            whatIf(SimulatorSample.Loan, factor = 1.0),
        )

        project(SimulatorSample.Ahead, plan, SimulatorRange.OneYear, Random(1))?.oneOff.shouldBeNull()
        // The first car's tyres are switched off.
        project(SimulatorSample.Ahead, plans.mapNotNull { it.whatIf }, SimulatorRange.OneYear, Random(1))
            ?.oneOff.shouldBeNull()
    }

    @Test
    fun `without months ahead there's nothing to project`() {
        val ahead = SimulatorSample.Ahead.copy(months = null)

        project(ahead, emptyList(), SimulatorRange.OneYear, Random(1)).shouldBeNull()
    }

    @Test
    fun `a one-off's preview is its month, with it and without it`() {
        val tyres = SimulatorSample.draft().copy(title = "Winter tyres", amount = 420.0, month = YearMonth.of(2027, 11))

        val preview = preview(tyres, plans, SimulatorSample.Ahead, factor = 1.0).shouldNotBeNull()

        val month = preview.month.shouldNotBeNull()
        month.month shouldBe YearMonth.of(2027, 11)
        month.share shouldBe ((1_480.0 + 278.47 + 420.0) / 1_980.0 plusOrMinus 0.0001)
        month.pressure shouldBe Pressure.High
        preview.shareBefore shouldBe ((1_480.0 + 278.47) / 1_980.0 plusOrMinus 0.0001)
    }

    @Test
    fun `a repeating amount's preview is its busiest month, or its first for money in`() {
        // Every month from April 2027, after the car's down payment: March, with the car's insurance, is the busiest
        val tickets = SimulatorSample.draft().copy(
            type = ItemType.Repeating,
            title = "Concerts",
            amount = 100.0,
            month = YearMonth.of(2027, 4),
        )

        preview(tickets, plans, SimulatorSample.Ahead, 1.0)?.month?.month shouldBe YearMonth.of(2028, 3)
        val pay = tickets.copy(title = "Tutoring", income = true)
        preview(pay, plans, SimulatorSample.Ahead, 1.0)?.month?.month shouldBe YearMonth.of(2027, 4)
    }

    @Test
    fun `an item being changed is set against the others only`() {
        // The fuel from April, after the car's down payment
        val fuel = ItemDraft.of(SimulatorSample.Items[2]).copy(amount = 100.0, month = YearMonth.of(2027, 4))

        val month = preview(fuel, plans, SimulatorSample.Ahead, 1.0)?.month.shouldNotBeNull()

        // March 2028, its busiest month: the loan's payment, the insurance, and the fuel at its new amount, not at both
        month.month shouldBe YearMonth.of(2028, 3)
        month.spent shouldBe (218.47 + 480.0 + 100.0 plusOrMinus 0.001)
    }

    @Test
    fun `a financing's preview is its loan, and nothing without what it needs`() {
        val loan = ItemDraft.of(SimulatorSample.Items.first())

        preview(loan, plans, SimulatorSample.Ahead, 1.0)?.financing?.monthly shouldBe 218.47
        preview(loan.copy(price = 0.0), plans, SimulatorSample.Ahead, 1.0).shouldBeNull()
    }

    @Test
    fun `without a rate or months ahead, a preview has no month`() {
        val tyres = SimulatorSample.draft().copy(title = "Winter tyres", amount = 420.0)

        preview(tyres, plans, SimulatorSample.Ahead, factor = null)?.month.shouldBeNull()
        preview(tyres, plans, SimulatorSample.Ahead.copy(months = null), factor = 1.0)?.month.shouldBeNull()
    }
}
