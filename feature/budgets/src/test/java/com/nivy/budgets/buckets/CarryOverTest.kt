package com.nivy.budgets.buckets

import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.budgets.SampleSplit
import com.nivy.domain.usecase.split.Carried
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * What carrying the spending money over adds: the months the buckets' sheet's picker offers to carry
 * over from, and the lines the running month's "Spending money left" gets, on the sample November.
 */
class CarryOverTest {
    @Test
    fun `the picker offers the years from two years back to the running one, and opens on the running one`() {
        val choices = carryChoices(running = November, since = null, firstMonth = Early)

        choices.years shouldBe 2024..2026
        choices.openYear(now = null) shouldBe 2026
        choices.canPick(YearMonth.of(2024, 11)) shouldBe true
        choices.canPick(November) shouldBe true
    }

    @Test
    fun `the years that still have months to come are the running one's and after`() {
        val choices = carryChoices(running = November, since = null, firstMonth = Early)

        choices.hasMonthsToCome(2026) shouldBe true
        choices.hasMonthsToCome(2027) shouldBe true
        choices.hasMonthsToCome(2025) shouldBe false
        // December running: its year has none left to come
        carryChoices(running = YearMonth.of(2026, 12), since = null, firstMonth = Early).hasMonthsToCome(2026) shouldBe
            false
    }

    @Test
    fun `a month before the two years, or after the running one, can't be picked`() {
        val choices = carryChoices(running = November, since = null, firstMonth = Early)

        choices.canPick(YearMonth.of(2024, 10)) shouldBe false
        choices.canPick(YearMonth.of(2026, 12)) shouldBe false
    }

    @Test
    fun `the months to carry over from start with the first recorded one`() {
        // given the first transaction paid in March
        val choices = carryChoices(running = November, since = null, firstMonth = YearMonth.of(2026, 3))

        // then: March to November, this year only
        choices.years shouldBe 2026..2026
        choices.canPick(YearMonth.of(2026, 2)) shouldBe false
        choices.canPick(YearMonth.of(2026, 3)) shouldBe true
    }

    @Test
    fun `a month saved outside them stays pickable, its year offered, and the picker opens on it`() {
        // given: March 2024 saved, before the two years; and January 2027, after the running month
        val before = carryChoices(running = November, since = YearMonth.of(2024, 3), firstMonth = Early)
        val after = carryChoices(running = November, since = YearMonth.of(2027, 1), firstMonth = Early)

        // then: picked, its year there, the months around it still out of reach
        before.canPick(YearMonth.of(2024, 3)) shouldBe true
        before.canPick(YearMonth.of(2024, 4)) shouldBe false
        before.years shouldBe 2024..2026
        before.openYear(now = before.picked) shouldBe 2024
        after.canPick(YearMonth.of(2027, 1)) shouldBe true
        after.canPick(YearMonth.of(2026, 12)) shouldBe false
        after.years shouldBe 2024..2027
        after.openYear(now = after.picked) shouldBe 2027
    }

    @Test
    fun `reopened before the sheet is saved, the picker opens on the month picked now`() {
        // given: the sheet opened with the carry-over off, then March 2025 picked
        val choices = carryChoices(running = November, since = null, firstMonth = Early)

        // then: it reopens on 2025, and on the running year once it's off again
        choices.openYear(now = YearMonth.of(2025, 3)) shouldBe 2025
        choices.openYear(now = null) shouldBe 2026
    }

    @Test
    fun `turned off before the sheet is saved, the picker opens on the running year, not the month saved`() {
        val choices = carryChoices(running = November, since = YearMonth.of(2024, 3), firstMonth = Early)

        choices.openYear(now = null) shouldBe 2026
        choices.openYear(now = YearMonth.of(2025, 6)) shouldBe 2025
    }

    @Test
    fun `without a transaction, only the running month can be picked`() {
        val choices = carryChoices(running = November, since = null, firstMonth = null)

        choices.years shouldBe 2026..2026
        (1..12).map { YearMonth.of(2026, it) }.filter(choices::canPick) shouldBe listOf(November)
    }

    @Test
    fun `a first recorded month after the running one still leaves the running one`() {
        val choices = carryChoices(running = November, since = null, firstMonth = YearMonth.of(2027, 2))

        choices.years shouldBe 2026..2026
        choices.canPick(November) shouldBe true
        choices.canPick(YearMonth.of(2027, 2)) shouldBe false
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

    @Test
    fun `what the months before saved doesn't add to what's left a day, which stays this month's own`() {
        // given: June to October saved 430; November has 520.80 left for its 15 days to come
        val lines = carryLines(SampleSplit, since = June, carried = Carried(430.0, June))!!

        // when
        val aDay = carriedADay(SampleSplit, lines)

        // then: 34.72 a day, as without them
        aDay?.aDay shouldBe (520.8 / 15 plusOrMinus Tiny)
        aDay?.own shouldBe (520.8 / 15 plusOrMinus Tiny)
        aDay?.inAll shouldBe false
    }

    @Test
    fun `what the months before went over counts in full, all there is in all over the days left`() {
        // given: October went over by 100, so 420.80 in all for the 15 days to come
        val lines = carryLines(SampleSplit, since = October, carried = Carried(-100.0, October))!!

        // when
        val aDay = carriedADay(SampleSplit, lines)

        // then: 28.05 a day, this month's own 34.72 under it
        aDay?.aDay shouldBe (420.8 / 15 plusOrMinus Tiny)
        aDay?.own shouldBe (520.8 / 15 plusOrMinus Tiny)
        aDay?.inAll shouldBe true
    }

    @Test
    fun `gone over by more than this month has left, what's left a day falls below zero`() {
        // given: June to October went over by 600, so 79.20 over in all
        val lines = carryLines(SampleSplit, since = June, carried = Carried(-600.0, June))!!

        // when
        val aDay = carriedADay(SampleSplit, lines)

        // then: 5.28 over a day, this month's own still 34.72
        aDay?.aDay shouldBe (-79.2 / 15 plusOrMinus Tiny)
        aDay?.own shouldBe (520.8 / 15 plusOrMinus Tiny)
        aDay?.inAll shouldBe true
    }

    @Test
    fun `on the month's last day, no day is left to say it of`() {
        val lastDay = SampleSplit.copy(days = SampleSplit.elapsed)
        val lines = CarryLines(carried = -600.0, inAll = -79.2, first = June, last = October)

        carriedADay(lastDay, lines) shouldBe null
        carriedADay(lastDay, lines.copy(carried = 430.0, inAll = 950.8)) shouldBe null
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
