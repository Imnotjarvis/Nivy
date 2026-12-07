package com.nivy.budgets.buckets

import com.nivy.budgets.SampleSplit
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.YearMonth

/**
 * What carrying the spending money over adds: the months the buckets' sheet offers to carry over
 * from, and the lines the running month's "Spending money left" gets, on the sample November.
 */
class CarryOverTest {
    @Test
    fun `the months to carry over from run from the running one back two years, the latest first`() {
        val months = carryMonths(running = November, since = null)

        months.size shouldBe 25
        months.first() shouldBe November
        months.last() shouldBe YearMonth.of(2024, 11)
        months.zipWithNext().forEach { (month, next) -> next shouldBe month.minusMonths(1) }
    }

    @Test
    fun `a month picked before them, or after the running one, is among them, to be seen`() {
        carryMonths(running = November, since = June) shouldBe carryMonths(running = November, since = null)
        carryMonths(running = November, since = YearMonth.of(2024, 3)).first() shouldBe November
        carryMonths(running = November, since = YearMonth.of(2024, 3)).last() shouldBe YearMonth.of(2024, 3)
        carryMonths(running = November, since = YearMonth.of(2027, 1)).first() shouldBe YearMonth.of(2027, 1)
    }

    @Test
    fun `the running month adds what the months from the one picked to the one before didn't spend`() {
        // when: June to October didn't spend 430; November has 520.80 left of its 740.00
        val lines = carryLines(SampleSplit, since = June, carried = 430.0)

        // then
        lines?.carried shouldBe 430.0
        lines?.inAll shouldBe (950.8 plusOrMinus Tiny)
        lines?.first shouldBe June
        lines?.last shouldBe YearMonth.of(2026, 10)
    }

    @Test
    fun `below zero, what the months went over takes from what this one has left`() {
        val lines = carryLines(SampleSplit, since = June, carried = -600.0)

        lines?.carried shouldBe -600.0
        lines?.inAll shouldBe (-79.2 plusOrMinus Tiny)
    }

    @Test
    fun `carrying over from the month before, it's the span's first and last month`() {
        val lines = carryLines(SampleSplit, since = YearMonth.of(2026, 10), carried = 90.0)

        lines?.first shouldBe YearMonth.of(2026, 10)
        lines?.last shouldBe YearMonth.of(2026, 10)
    }

    @Test
    fun `nothing is said on another month, past or to come, nor with the carry-over off`() {
        carryLines(SampleSplit.copy(current = false), since = June, carried = 430.0) shouldBe null
        carryLines(SampleSplit, since = null, carried = null) shouldBe null
    }

    @Test
    fun `nothing is said carrying over from this month or a later one`() {
        carryLines(SampleSplit, since = November, carried = 0.0) shouldBe null
        carryLines(SampleSplit, since = YearMonth.of(2026, 12), carried = 0.0) shouldBe null
    }

    @Test
    fun `nothing is said while the month waits for its income`() {
        val waiting = SampleSplit.copy(salary = 0.0, setAside = 0.0, fromIncome = true)

        carryLines(waiting, since = June, carried = 430.0) shouldBe null
    }

    private companion object {
        const val Tiny = 1e-9

        /** The sample split's month, running on the 15th. */
        val November: YearMonth = YearMonth.of(2026, 11)
        val June: YearMonth = YearMonth.of(2026, 6)
    }
}
