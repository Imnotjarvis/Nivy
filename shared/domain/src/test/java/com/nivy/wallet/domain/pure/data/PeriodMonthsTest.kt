package com.nivy.wallet.domain.pure.data

import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class PeriodMonthsTest {

    @Test
    fun `six whole months are six`() {
        // when
        val months = monthsIn(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 11, 30), startDayOfMonth = 1)

        // then
        months shouldBe (6.0 plusOrMinus Tiny)
    }

    @Test
    fun `a month the period cuts counts as the share of its days in it`() {
        // when: June 16 to 30, 15 of its 30 days, then five whole months
        val months = periodMonths(LocalDate.of(2026, 6, 16), LocalDate.of(2026, 11, 30), startDayOfMonth = 1)

        // then
        months.map { it.month } shouldBe (6..11).map { YearMonth.of(2026, it) }
        months.first().months shouldBe (0.5 plusOrMinus Tiny)
        months.first().cut shouldBe true
        months.drop(1).all { it.months == 1.0 && !it.cut } shouldBe true
        months.sumOf { it.months } shouldBe (5.5 plusOrMinus Tiny)
    }

    @Test
    fun `months follow the day they start on`() {
        // when: months from the 25th, October 25 to November 24 is one of them, whole
        val months = periodMonths(LocalDate.of(2026, 10, 25), LocalDate.of(2026, 11, 24), startDayOfMonth = 25)

        // then
        months shouldBe listOf(
            PeriodMonth(
                month = YearMonth.of(2026, 10),
                monthFirst = LocalDate.of(2026, 10, 25),
                monthLast = LocalDate.of(2026, 11, 24),
                first = LocalDate.of(2026, 10, 25),
                last = LocalDate.of(2026, 11, 24),
            ),
        )
        months.single().months shouldBe 1.0
    }

    @Test
    fun `a calendar month is two months' parts when months start on another day`() {
        // when: November, with months from the 25th: 24 of the 31 days from October 25, then 6 of the
        // 30 from November 25
        val months = monthsIn(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), startDayOfMonth = 25)

        // then
        months shouldBe ((24.0 / 31 + 6.0 / 30) plusOrMinus Tiny)
    }

    @Test
    fun `a start day past a month's end is its last day`() {
        // then: with months from the 31st, February's starts on the 28th, January's ends the day before
        monthOf(LocalDate.of(2026, 2, 27), startDayOfMonth = 31) shouldBe YearMonth.of(2026, 1)
        monthOf(LocalDate.of(2026, 2, 28), startDayOfMonth = 31) shouldBe YearMonth.of(2026, 2)
        periodMonths(LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 30), startDayOfMonth = 31).single().cut shouldBe
            false
    }

    @Test
    fun `a period that ends before it starts has no months`() {
        monthsIn(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 1), startDayOfMonth = 1) shouldBe 0.0
    }

    private companion object {
        const val Tiny = 1e-9
    }
}
