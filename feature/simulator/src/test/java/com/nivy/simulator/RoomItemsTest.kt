package com.nivy.simulator

import com.nivy.data.model.SimulationItem
import com.nivy.data.model.SimulationItemId
import com.nivy.data.model.SimulationItemKind
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.wallet.domain.pure.simulator.Financing
import com.nivy.wallet.domain.pure.simulator.WhatIf
import com.nivy.wallet.ui.component.likelihood
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.YearMonth
import java.util.UUID

/**
 * Which expenses the panel "How much it can cost" explores, the range each is judged over, the one
 * it explores first, and the first car's figures, each item's largest value at its range.
 */
class RoomItemsTest {
    private val plans = SimulatorSample.Items.map { PlanItem(it, if (it.on) whatIf(it.kind, 1.0) else null) }

    @Test
    fun `the expenses switched on are explored, a loan over the range that holds its payments`() {
        // given the first car, a year ahead: the loan's last payment in March 2032, after five years

        // when
        val items = roomItems(plans, SimulatorSample.Ahead, SimulatorRange.OneYear)

        // then the winter tyres are switched off
        items.map { it.item.title.value to it.range } shouldBe listOf(
            "Car loan" to SimulatorRange.FiveYears,
            "Car insurance" to SimulatorRange.OneYear,
            "Fuel" to SimulatorRange.OneYear,
        )
        items.map { it.whatIf } shouldBe plans.mapNotNull { it.whatIf }
    }

    @Test
    fun `a loan is judged over the range chosen, or the shortest longer one that holds its last payment`() {
        // given loans from March 2027, the months from December 2026
        val first = YearMonth.of(2026, 12)
        fun loan(payments: Int, final: Double = 0.0) = WhatIf.Financed(
            Financing(price = 15_900.0, downPayment = 4_900.0, payments, rate = 0.0645, finalPayment = final),
            start = YearMonth.of(2027, 3),
        )

        // then 8 payments end in November 2027, the year's last month: the range chosen holds them,
        // never a shorter one
        judgedRange(loan(8), SimulatorRange.FiveYears, first) shouldBe SimulatorRange.FiveYears
        judgedRange(loan(8), SimulatorRange.OneYear, first) shouldBe SimulatorRange.OneYear
        // A final payment after 8 falls in December 2027, after the year; after 7, in November
        judgedRange(loan(8, final = 1_000.0), SimulatorRange.OneYear, first) shouldBe SimulatorRange.TwoYears
        judgedRange(loan(7, final = 1_000.0), SimulatorRange.TwoYears, first) shouldBe SimulatorRange.TwoYears
        // 60 end in March 2032, after five years
        judgedRange(loan(60), SimulatorRange.OneYear, first) shouldBe SimulatorRange.FiveYears
        judgedRange(loan(60), SimulatorRange.TwoYears, first) shouldBe SimulatorRange.FiveYears
        // A repeating amount or a one-off is judged over the range chosen
        judgedRange(WhatIf.Repeating(60.0, 1, YearMonth.of(2027, 3)), SimulatorRange.TwoYears, first) shouldBe
            SimulatorRange.TwoYears
        judgedRange(WhatIf.Once(420.0, YearMonth.of(2027, 11)), SimulatorRange.FiveYears, first) shouldBe
            SimulatorRange.FiveYears
    }

    @Test
    fun `money in, or what moves no month's end within its range, isn't explored`() {
        // given a pay rise, tyres after the year, and a loan bought in November 2031, the last of five
        // years: its first payment falls after them
        val items = listOf(
            item(11, SimulationItemKind.Repeating(Amount, PositiveInt.unsafe(1), YearMonth.of(2027, 3), null, true)),
            item(12, SimulationItemKind.Once(Amount, YearMonth.of(2027, 12), income = false)),
            item(13, SimulatorSample.Loan.copy(start = YearMonth.of(2031, 11))),
        )

        // when
        val explored = roomItems(plansOf(items), SimulatorSample.Ahead, SimulatorRange.OneYear)

        // then
        explored.shouldBeEmpty()
    }

    @Test
    fun `the item explored is the one chosen, else the one that costs the most within its range`() {
        // given the loan's 4,900 down, 316 of costs and 56 payments of 218.47 within five years, the
        // fuel's 9 months of 60 and the insurance's 480 within the year
        val items = roomItems(plans, SimulatorSample.Ahead, SimulatorRange.OneYear)
        val fuel = SimulatorSample.Items[2]

        // then
        exploredItem(items, chosen = null, SimulatorSample.Ahead)?.item shouldBe Loan
        exploredItem(items, chosen = fuel.id, SimulatorSample.Ahead)?.item shouldBe fuel
        // Without the loan, 540 of fuel against 480 of insurance; and the loan chosen isn't there
        val withoutLoan = roomItems(plans.drop(1), SimulatorSample.Ahead, SimulatorRange.OneYear)
        exploredItem(withoutLoan, chosen = Loan.id, SimulatorSample.Ahead)?.item shouldBe fuel
    }

    @Test
    fun `one-offs, repeating amounts and loans alike, the costliest within its range is explored`() {
        // given a laptop in June 2027, a phone before it, 3,000 a year from February 2027, and larger
        // amounts that don't count: money in, and a one-off after the year
        val kinds = listOf(
            SimulationItemKind.Once(PositiveDouble.unsafe(400.0), YearMonth.of(2027, 3), income = false),
            SimulationItemKind.Once(PositiveDouble.unsafe(1_400.0), YearMonth.of(2027, 6), income = false),
            SimulationItemKind.Once(PositiveDouble.unsafe(5_000.0), YearMonth.of(2027, 4), income = true),
            SimulationItemKind.Once(PositiveDouble.unsafe(9_000.0), YearMonth.of(2027, 12), income = false),
            SimulationItemKind.Repeating(
                PositiveDouble.unsafe(3_000.0),
                PositiveInt.unsafe(12),
                YearMonth.of(2027, 2),
                until = null,
                income = false,
            ),
        )
        val items = kinds.mapIndexed { index, kind -> item(index.toLong(), kind) }

        // when
        val explorable = roomItems(plansOf(items), SimulatorSample.Ahead, SimulatorRange.OneYear)

        // then the yearly 3,000 falls once within the year, more than the laptop
        explorable.map { it.item } shouldBe listOf(items[0], items[1], items[4])
        exploredItem(explorable, chosen = null, SimulatorSample.Ahead)?.item shouldBe items[4]
        // with the loan too, its 17,450.32 over five years
        val withLoan = roomItems(plansOf(items + Loan), SimulatorSample.Ahead, SimulatorRange.OneYear)
        exploredItem(withLoan, chosen = null, SimulatorSample.Ahead)?.item shouldBe Loan
    }

    @Test
    fun `the first car's figures, each item at its range`() {
        // given the floors of zero and of 3,000, a year and five years ahead
        fun largest(title: String, range: SimulatorRange, floor: Double): Double? {
            val item = SimulatorSample.Items.first { it.title.value == title }
            val room = SimulatorSample.state(range = range, floor = floor, explored = item.id).room.shouldNotBeNull()
            room.explored.item shouldBe item
            return room.under.largest(share = 0.1)
        }

        // then the loan, judged over five years whatever the range, up to 34,500 and 31,000
        largest("Car loan", SimulatorRange.OneYear, 0.0) shouldBe 34_500.0
        largest("Car loan", SimulatorRange.OneYear, 3_000.0) shouldBe 31_000.0
        largest("Car loan", SimulatorRange.FiveYears, 3_000.0) shouldBe 31_000.0
        largest("Fuel", SimulatorRange.OneYear, 0.0) shouldBe 820.0
        largest("Fuel", SimulatorRange.OneYear, 3_000.0) shouldBe 485.0
        largest("Fuel", SimulatorRange.FiveYears, 0.0) shouldBe 415.0
        largest("Fuel", SimulatorRange.FiveYears, 3_000.0) shouldBe 355.0
        largest("Car insurance", SimulatorRange.OneYear, 0.0) shouldBe 6_050.0
        largest("Car insurance", SimulatorRange.OneYear, 3_000.0) shouldBe 3_050.0
        largest("Car insurance", SimulatorRange.FiveYears, 0.0) shouldBe 4_200.0
        largest("Car insurance", SimulatorRange.FiveYears, 3_000.0) shouldBe 2_950.0
        // 31,000 is 60 payments of 513.57, 34,500 of 581.97
        financing(SimulatorSample.Loan, 1.0).copy(price = 31_000.0).monthly shouldBe 513.57
        financing(SimulatorSample.Loan, 1.0).copy(price = 34_500.0).monthly shouldBe 581.97
    }

    @Test
    fun `a one-off's figures are as before`() {
        // given the laptop alone, a year ahead
        val laptop = listOf(SimulatorSample.Laptop)

        // when
        val room = SimulatorSample.state(items = laptop).room.shouldNotBeNull()
        val floored = SimulatorSample.state(items = laptop, floor = 3_000.0).room.shouldNotBeNull()

        // then up to 11,000 keeps the risk of dipping below zero under 10%, 8,450 over 3,000; at
        // 12,000 the risk is 40%, and at its price of 1,400 under 1%
        room.explored.range shouldBe SimulatorRange.OneYear
        room.under.largest(share = 0.1) shouldBe 11_000.0
        floored.under.largest(share = 0.1) shouldBe 8_450.0
        likelihood(room.under.count(12_000.0), room.under.runs) shouldBe "40%"
        likelihood(floored.under.count(1_400.0), floored.under.runs) shouldBe "under 1%"
    }

    private companion object {
        val Amount: PositiveDouble = PositiveDouble.unsafe(100.0)
        val Loan = SimulatorSample.Items[0]

        fun item(order: Long, kind: SimulationItemKind) = Loan.copy(
            id = SimulationItemId(UUID(3L, order)),
            kind = kind,
        )

        // The items switched on, in the base currency.
        fun plansOf(items: List<SimulationItem>) = items.map { PlanItem(it, whatIf(it.kind, 1.0)) }
    }
}
