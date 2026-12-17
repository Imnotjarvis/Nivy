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
    fun `the spending money's row is all that isn't spent, the running month's too, as the total and the last bar`() {
        // when
        val soFar = soFar(SixMonths)!!
        val last = soFar.bars.last()!!

        // then: the 430 the months over carried and November's 640.80
        soFar.notSpent shouldBe (1_070.80 plusOrMinus Cent)
        // so the three rows add up to the panel's total, and to the last bar
        (soFar.invested + soFar.setAside + soFar.notSpent) shouldBe (soFar.total plusOrMinus Cent)
        (last.invested + last.setAside + last.notSpent) shouldBe (soFar.total plusOrMinus Cent)
    }

    @Test
    fun `below zero, what isn't spent counts the running month's left against what went over`() {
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

        // then: 220 over, less August's 100
        soFar.notSpent shouldBe (-120.0 plusOrMinus Cent)
        soFar.bars.last()!!.notSpent shouldBe (soFar.notSpent plusOrMinus Cent)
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
    fun `a month the range cuts adds what it invested and set aside, not what it didn't spend`() {
        // given June's second half, over though not whole, July, and August running
        val range = range(
            listOf(HalfJune, month(2026, 7, 2_050.0, 860.0), month(2026, 8, 2_300.0, 350.0, elapsed = 0.5))
        )

        // when
        val soFar = soFar(range)!!

        // then: June's half kept 90, but only July, 80 over, carries; August has 630 left
        soFar.bars.map { it!!.invested } shouldBe listOf(150.0, 450.0, 750.0)
        soFar.bars.map { it!!.setAside } shouldBe listOf(210.0, 620.0, 1_080.0)
        soFar.bars.map { it!!.notSpent }.zip(listOf(0.0, -80.0, 550.0)).forEach { (amount, expected) ->
            amount shouldBe (expected plusOrMinus Cent)
        }
        soFar.carried shouldBe (-80.0 plusOrMinus Cent)
        soFar.leftNow!! shouldBe (630.0 plusOrMinus Cent)
        // 750 invested over two months and a half
        soFar.investedAMonth!! shouldBe (300.0 plusOrMinus Cent)
    }

    @Test
    fun `a running month the range cuts has nothing left to tell`() {
        // given July, and August running, the range ending on its 20th
        val august = month(2026, 8, 2_300.0, 350.0, elapsed = 0.5)
            .copy(last = LocalDate.of(2026, 8, 20), cut = true)
        val range = range(listOf(month(2026, 7, 2_050.0, 860.0), august))

        // when
        val soFar = soFar(range)!!

        // then
        soFar.carried shouldBe (-80.0 plusOrMinus Cent)
        soFar.leftNow.shouldBeNull()
        soFar.bars.map { it!!.notSpent }.zip(listOf(-80.0, -80.0)).forEach { (amount, expected) ->
            amount shouldBe (expected plusOrMinus Cent)
        }
    }

    @Test
    fun `what the months over carried is what the spending money's headline says they kept`() {
        // given ranges with cut months and without: June's half and October's first third
        val octoberThird = month(2026, 10, 2_000.0, 300.0).copy(
            last = LocalDate.of(2026, 10, 10),
            months = 10.0 / 31,
            elapsed = 10.0 / 31,
            whole = false,
            cut = true,
        )
        val ranges = listOf(
            SixMonths,
            range(listOf(HalfJune) + SixMonths.parts.drop(1)),
            range(listOf(HalfJune) + SixMonths.parts.subList(1, 4) + octoberThird),
            range(SixMonths.parts.drop(4) + ToCome),
        )

        // then
        ranges.forEach { range -> soFar(range)!!.carried shouldBe (kept(range)!!.amount plusOrMinus Cent) }
    }

    @Test
    fun `a year at a time, nothing still to come is counted, and what's left now is the running month's`() {
        // given 2024 to 2027 a month at a time, 1,200 of spending money each: the months over kept
        // 100, November 2026 is half gone with 700 left, and the months after it are to come
        val months = (2024..2027).flatMap { year -> (1..12).map { YearMonth.of(year, it) } }.map { calendar ->
            val elapsed = when {
                calendar < YearMonth.of(2026, 11) -> 1.0
                calendar == YearMonth.of(2026, 11) -> 0.5
                else -> 0.0
            }
            val spent = if (elapsed == 1.0) 1_100.0 else 1_000.0 * elapsed
            month(calendar.year, calendar.monthValue, 2_460.0, spent, elapsed).copy(setAside = 400.0)
        }
        val years = byYear(months.map { RangeMonth(it.first, it, emptyList()) }).map { it.part }
        val range = range(years, step = ChartStep.Year).copy(months = months.toImmutableList())

        // when
        val soFar = soFar(range)!!

        // then: 2026's bar is the buckets at November's end; 2027, all to come, has none
        soFar.bars.map { it?.invested } shouldBe listOf(3_600.0, 7_200.0, 10_500.0, null)
        soFar.bars.map { it?.setAside } shouldBe listOf(4_800.0, 9_600.0, 14_000.0, null)
        soFar.bars.map { it?.notSpent }.zip(listOf(1_200.0, 2_400.0, 4_100.0)).forEach { (amount, expected) ->
            amount!! shouldBe (expected plusOrMinus Cent)
        }
        soFar.invested shouldBe (10_500.0 plusOrMinus Cent)
        soFar.setAside shouldBe (14_000.0 plusOrMinus Cent)
        // The 34 months over, then November's 700 left
        soFar.carried shouldBe (3_400.0 plusOrMinus Cent)
        soFar.leftNow!! shouldBe (700.0 plusOrMinus Cent)
        // Over the 35 months started.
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
                running = elapsed > 0 && elapsed < 1,
                salary = salary,
                bills = Bills,
                investments = Invested,
                setAside = salary * SetAsideShare,
                spent = spent,
            )
        }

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

        // June's second half, over though the range cuts it.
        val HalfJune = month(2026, 6, 2_100.0, 320.0).copy(
            first = LocalDate.of(2026, 6, 16),
            months = 0.5,
            elapsed = 0.5,
            whole = false,
            cut = true,
            salary = 1_050.0,
            bills = 280.0,
            investments = 150.0,
            setAside = 210.0,
        )

        // December and January, nothing of them gone yet.
        val ToCome = listOf(month(2026, 12, 2_000.0, 0.0, elapsed = 0.0), month(2027, 1, 2_000.0, 0.0, elapsed = 0.0))
    }
}
