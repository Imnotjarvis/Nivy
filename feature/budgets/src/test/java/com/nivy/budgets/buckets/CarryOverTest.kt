package com.nivy.budgets.buckets

import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.budgets.SampleSplit
import com.nivy.budgets.range.Carried
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * What carrying the spending money over adds: the months the buckets' sheet offers to carry over
 * from, and the lines the running month's "Spending money left" gets, on the sample November.
 */
class CarryOverTest {
    @Test
    fun `the months to carry over from run from the running one back two years, the latest first`() {
        val months = carryMonths(running = November, since = null, firstMonth = Early)

        months.size shouldBe 25
        months.first() shouldBe November
        months.last() shouldBe YearMonth.of(2024, 11)
        months.zipWithNext().forEach { (month, next) -> next shouldBe month.minusMonths(1) }
    }

    @Test
    fun `a month picked before them, or after the running one, is among them, to be seen`() {
        carryMonths(running = November, since = June, firstMonth = Early) shouldBe
            carryMonths(running = November, since = null, firstMonth = Early)
        carryMonths(running = November, since = YearMonth.of(2024, 3), firstMonth = Early).first() shouldBe November
        carryMonths(running = November, since = YearMonth.of(2024, 3), firstMonth = Early).last() shouldBe
            YearMonth.of(2024, 3)
        carryMonths(running = November, since = YearMonth.of(2027, 1), firstMonth = Early).first() shouldBe
            YearMonth.of(2027, 1)
    }

    @Test
    fun `the months to carry over from start with the first recorded one`() {
        // given the first transaction paid in March
        val march = YearMonth.of(2026, 3)

        // then: November back to March; a month picked before it still there to see
        carryMonths(running = November, since = null, firstMonth = march) shouldBe
            (11 downTo 3).map { YearMonth.of(2026, it) }
        carryMonths(running = November, since = YearMonth.of(2026, 1), firstMonth = march).last() shouldBe
            YearMonth.of(2026, 1)
    }

    @Test
    fun `without a transaction, only the running month is offered, and a month picked to see`() {
        carryMonths(running = November, since = null, firstMonth = null) shouldBe listOf(November)
        carryMonths(running = November, since = YearMonth.of(2026, 9), firstMonth = null) shouldBe
            listOf(November, YearMonth.of(2026, 10), YearMonth.of(2026, 9))
    }

    @Test
    fun `the running month adds what the months from the one picked to the one before didn't spend`() {
        // when: June to October didn't spend 430; November has 520.80 left of its 740.00
        val lines = carryLines(SampleSplit, since = June, carried = Carried(430.0, June))

        // then
        lines?.carried shouldBe 430.0
        lines?.inAll shouldBe (950.8 plusOrMinus Tiny)
        lines?.first shouldBe June
        lines?.last shouldBe YearMonth.of(2026, 10)
    }

    @Test
    fun `below zero, what the months went over takes from what this one has left`() {
        val lines = carryLines(SampleSplit, since = June, carried = Carried(-600.0, June))

        lines?.carried shouldBe -600.0
        lines?.inAll shouldBe (-79.2 plusOrMinus Tiny)
    }

    @Test
    fun `carrying over from the month before, it's the span's first and last month`() {
        val lines = carryLines(SampleSplit, since = October, carried = Carried(90.0, October))

        lines?.first shouldBe YearMonth.of(2026, 10)
        lines?.last shouldBe YearMonth.of(2026, 10)
    }

    @Test
    fun `the months named are the ones really counted, from the first recorded one`() {
        // when: carrying over from June, the first transaction paid in October
        val lines = carryLines(SampleSplit, since = June, carried = Carried(350.0, October))

        // then: "in Oct", not "in Jun - Oct"
        lines?.first shouldBe October
        lines?.last shouldBe October
        lines?.carried shouldBe 350.0
    }

    @Test
    fun `with months from the 10th, the running month turns on the 10th, and the lines read the same month`() {
        // given: on November 9th, October's month runs, from October 10th
        val ninth = FixedTimeProvider(LocalDateTime.of(2026, 11, 9, 12, 0))
        val tenth = FixedTimeProvider(LocalDateTime.of(2026, 11, 10, 12, 0))
        val october = SampleSplit.copy(firstDay = LocalDate.of(2026, 10, 10))

        // then
        runningMonth(startDayOfMonth = 10, timeProvider = ninth) shouldBe October
        runningMonth(startDayOfMonth = 10, timeProvider = tenth) shouldBe November
        // Carrying over from September, the split that starts on October 10th counts up to September.
        val lines = carryLines(october, since = YearMonth.of(2026, 9), carried = Carried(90.0, YearMonth.of(2026, 9)))
        lines?.last?.plusMonths(1) shouldBe runningMonth(startDayOfMonth = 10, timeProvider = ninth)
        carryLines(october, since = October, carried = Carried(90.0, October)) shouldBe null
    }

    @Test
    fun `nothing is said on another month, past or to come, nor with the carry-over off`() {
        carryLines(SampleSplit.copy(current = false), since = June, carried = Carried(430.0, June)) shouldBe null
        carryLines(SampleSplit, since = null, carried = null) shouldBe null
    }

    @Test
    fun `nothing is said carrying over from this month or a later one`() {
        carryLines(SampleSplit, since = November, carried = null) shouldBe null
        carryLines(SampleSplit, since = YearMonth.of(2026, 12), carried = null) shouldBe null
    }

    @Test
    fun `nothing is said while the month waits for its income`() {
        val waiting = SampleSplit.copy(salary = 0.0, setAside = 0.0, fromIncome = true)

        carryLines(waiting, since = June, carried = Carried(430.0, June)) shouldBe null
    }

    private companion object {
        const val Tiny = 1e-9

        /** The sample split's month, running on the 15th. */
        val November: YearMonth = YearMonth.of(2026, 11)
        val June: YearMonth = YearMonth.of(2026, 6)
        val October: YearMonth = YearMonth.of(2026, 10)

        // Long before the months the sheet offers.
        val Early: YearMonth = YearMonth.of(2020, 1)
    }
}
