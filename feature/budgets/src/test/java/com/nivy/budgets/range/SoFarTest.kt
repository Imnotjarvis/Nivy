package com.nivy.budgets.range

import com.nivy.wallet.domain.pure.chart.ChartStep
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * The buckets built up part after part. June to November 2026 seen on November 15th, the salary
 * each month's income with 20% of it set aside, 560 of bills and 300 invested a month: five months
 * over, two of them over their spending money, and November half gone.
 */
class SoFarTest {
    @Test
    fun `each month adds what it invested, set aside and didn't spend, from the range's first on`() {
        // when
        val bars = soFar(SixMonths)!!.bars.map { it!! }

        // then
        bars.map { it.invested } shouldBe listOf(300.0, 600.0, 900.0, 1_200.0, 1_500.0, 1_800.0)
        bars.map { it.setAside } shouldBe listOf(420.0, 830.0, 1_290.0, 1_720.0, 2_120.0, 2_550.0)
        // +180, -80, +280, -40, +90, and November's 640.80 left so far
        val notSpent = listOf(180.0, 100.0, 380.0, 340.0, 430.0, 1_070.80)
        bars.map { it.notSpent }.zip(notSpent).forEach { (amount, expected) ->
            amount shouldBe (expected plusOrMinus Cent)
        }
    }

    @Test
    fun `what isn't spent is what the months over carried and what the running one has left`() {
        // when
        val soFar = soFar(SixMonths)!!

        // then
        soFar.invested shouldBe (1_800.0 plusOrMinus Cent)
        soFar.setAside shouldBe (2_550.0 plusOrMinus Cent)
        soFar.carried shouldBe (430.0 plusOrMinus Cent)
        soFar.leftNow!! shouldBe (640.80 plusOrMinus Cent)
        // 1,800 + 2,550 + 430 + 640.80
        soFar.total shouldBe (5_420.80 plusOrMinus Cent)
        soFar.investedAMonth!! shouldBe (300.0 plusOrMinus Cent)
    }

    @Test
    fun `months still to come keep their places, adding nothing`() {
        // given October, November running, and December and January still to come
        val range = range(SixMonths.parts.drop(4) + ToCome)

        // when
        val soFar = soFar(range)!!

        // then: a bar for October and November, none for the two to come
        soFar.bars.map { it?.invested } shouldBe listOf(300.0, 600.0, null, null)
        soFar.invested shouldBe (600.0 plusOrMinus Cent)
        soFar.setAside shouldBe (830.0 plusOrMinus Cent)
        soFar.carried shouldBe (90.0 plusOrMinus Cent)
        soFar.leftNow!! shouldBe (640.80 plusOrMinus Cent)
        soFar.total shouldBe (2_160.80 plusOrMinus Cent)
        // Over the two months that have started.
        soFar.investedAMonth!! shouldBe (300.0 plusOrMinus Cent)
    }

    @Test
    fun `below zero, the months that went over took more than the others kept`() {
        // given June, 180 under its spending money, July 400 over, and August running with 100 left
        val range = range(
            listOf(
                month(2026, 6, 2_100.0, 640.0),
                month(2026, 7, 2_050.0, 1_180.0),
                month(2026, 8, 2_300.0, 880.0, elapsed = 0.5),
            )
        )

        // when
        val soFar = soFar(range)!!

        // then
        soFar.bars.map { it!!.notSpent }.zip(listOf(180.0, -220.0, -120.0)).forEach { (amount, expected) ->
            amount shouldBe (expected plusOrMinus Cent)
        }
        soFar.carried shouldBe (-220.0 plusOrMinus Cent)
        soFar.leftNow!! shouldBe (100.0 plusOrMinus Cent)
        // 900 invested and 1,290 set aside, less the 120 gone over
        soFar.total shouldBe (2_070.0 plusOrMinus Cent)
    }

    @Test
    fun `a first month the range cuts carries what it didn't spend, and counts as much of a month`() {
        // given June's second half, over though not whole, July, and August running
        val june = month(2026, 6, 2_100.0, 320.0).copy(
            first = LocalDate.of(2026, 6, 16),
            months = 0.5,
            elapsed = 0.5,
            whole = false,
            salary = 1_050.0,
            bills = 280.0,
            investments = 150.0,
            setAside = 210.0,
        )
        val range = range(listOf(june, month(2026, 7, 2_050.0, 860.0), month(2026, 8, 2_300.0, 350.0, elapsed = 0.5)))

        // when
        val soFar = soFar(range)!!

        // then: June's half kept 90, July went 80 over, August has 630 left
        soFar.bars.map { it!!.invested } shouldBe listOf(150.0, 450.0, 750.0)
        soFar.carried shouldBe (10.0 plusOrMinus Cent)
        soFar.leftNow!! shouldBe (630.0 plusOrMinus Cent)
        // 750 invested over two months and a half
        soFar.investedAMonth!! shouldBe (300.0 plusOrMinus Cent)
    }

    @Test
    fun `a year at a time, the running year has what's left of it`() {
        // given 2024 and 2025, over, and 2026 ten months and a half gone
        val range = range(
            listOf(year(2024, 9_000.0), year(2025, 10_000.0), year(2026, 8_000.0, elapsed = 10.5)),
            step = ChartStep.Year,
        )

        // when
        val soFar = soFar(range)!!

        // then: 2024 kept 600 and 2025 went 400 over; 2026 has 1,600 left
        soFar.bars.map { it!!.invested } shouldBe listOf(3_600.0, 7_200.0, 10_800.0)
        soFar.carried shouldBe (200.0 plusOrMinus Cent)
        soFar.leftNow!! shouldBe (1_600.0 plusOrMinus Cent)
        soFar.total shouldBe (27_000.0 plusOrMinus Cent)
        // 10,800 over the three years' 36 months
        soFar.investedAMonth!! shouldBe (300.0 plusOrMinus Cent)
    }

    @Test
    fun `nothing has built up before the range's first month starts`() {
        // given December and January, both still to come
        val range = range(ToCome)

        // then
        soFar(range).shouldBeNull()
    }

    private companion object {
        const val Cent = 0.01
        const val Bills = 560.0
        const val Invested = 300.0
        const val SetAsideShare = 0.2

        // A month of [year], its salary that month's income with 20% of it set aside, over unless
        // [elapsed] says less.
        fun month(year: Int, number: Int, salary: Double, spent: Double, elapsed: Double = 1.0): RangePart {
            val calendar = YearMonth.of(year, number)
            return RangePart(
                first = calendar.atDay(1),
                last = calendar.atEndOfMonth(),
                months = 1.0,
                elapsed = elapsed,
                whole = elapsed == 1.0,
                salary = salary,
                bills = Bills,
                investments = Invested,
                setAside = salary * SetAsideShare,
                spent = spent,
            )
        }

        // A year of months of 2,000 each, 500 of bills, 300 invested and 400 set aside a month.
        fun year(number: Int, spent: Double, elapsed: Double = 12.0) = RangePart(
            first = LocalDate.of(number, 1, 1),
            last = LocalDate.of(number, 12, 31),
            months = 12.0,
            elapsed = elapsed,
            whole = elapsed == 12.0,
            salary = 24_000.0,
            bills = 6_000.0,
            investments = 3_600.0,
            setAside = 4_800.0,
            spent = spent,
        )

        fun range(parts: List<RangePart>, step: ChartStep = ChartStep.Month) = BudgetRange(
            step = step,
            parts = parts.toImmutableList(),
            whereItWent = persistentListOf(),
            budgets = persistentListOf(),
        )

        // The mock-ups' sample: June to November, November half gone.
        val SixMonths = range(
            listOf(
                month(2026, 6, 2_100.0, 640.0),
                month(2026, 7, 2_050.0, 860.0),
                month(2026, 8, 2_300.0, 700.0),
                month(2026, 9, 2_150.0, 900.0),
                month(2026, 10, 2_000.0, 650.0),
                month(2026, 11, 2_150.0, 219.20, elapsed = 0.5),
            )
        )

        // December and January, nothing of them gone yet.
        val ToCome = listOf(month(2026, 12, 2_000.0, 0.0, elapsed = 0.0), month(2027, 1, 2_000.0, 0.0, elapsed = 0.0))
    }
}
