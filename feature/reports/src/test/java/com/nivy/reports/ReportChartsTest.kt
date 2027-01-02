package com.nivy.reports

import com.nivy.base.model.TransactionType
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.domain.usecase.account.AdjustAccountBalanceUseCase.Companion.AdjustTitle
import com.nivy.reports.usecase.ReportCharts
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.split.CategorySpend
import com.nivy.wallet.ui.component.BarLook
import com.nivy.wallet.utils.AmountKind
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant
import java.time.YearMonth

/** What a report's charts draw on November 15, 2026: its expenses by category, and its months. */
class ReportChartsTest : ReportViewModelFixture() {
    @Test
    fun `the categories are the largest first, in the main currency, and come to the expenses`() {
        // given: 15.00 EUR of the food was 30.00 USD, and the second rent isn't in the statistics
        val bus = expense(bank, 2.5, "2026-11-09T10:00:00Z", category = null)
        transactions = transactions + bus + expense(bank, 900.0, "2026-11-10T10:00:00Z", rent).leftOut()

        // then
        report(ReportScreenEvent.OnFilter(filter())) {
            charts.categories shouldContainExactly
                listOf(CategorySpend("Rent", 100.0), CategorySpend("Food", 35.0), CategorySpend(null, 2.5))
            charts.categories.sumOf { it.amount } shouldBe expenses
        }
    }

    @Test
    fun `the months go from the first with anything to the running one, transfers apart`() {
        // when: over the whole year
        charts(from = "2026-01-01", to = "2026-12-31") {
            // then
            months.map { it.month to it.look } shouldContainExactly listOf(
                YearMonth.of(2026, 10) to BarLook.Whole,
                YearMonth.of(2026, 11) to BarLook.NotFinishedYet,
            )
            months.map { it.sums.income.toDouble() } shouldContainExactly listOf(0.0, 1_000.0)
            months.map { it.sums.expense.toDouble() } shouldContainExactly listOf(5.0, 135.0)
            months.map { it.sums.transferExpense.toDouble() } shouldContainExactly listOf(0.0, 50.0)
        }
    }

    @Test
    fun `a month the period has only some days of is part of one, and one with nothing in it stays`() {
        // given
        transactions = transactions + expense(bank, 7.0, "2026-08-20T10:00:00Z", food)

        // when
        charts(from = "2026-08-15", to = "2026-10-25") {
            // then
            months.map { it.look } shouldContainExactly listOf(BarLook.PartOf, BarLook.Whole, BarLook.PartOf)
            months.map { it.sums.expense.toDouble() } shouldContainExactly listOf(7.0, 0.0, 5.0)
        }
    }

    @Test
    fun `the months start on the day they do everywhere, and all time from a whole one`() {
        // given: with months from the 5th, what was paid on November 1 and 3 is October's
        periodState.setStartDayOfMonth(5)

        // when
        report(ReportScreenEvent.OnFilter(filter(period = TimePeriod.allTime(FixedTime)))) {
            // then
            charts.months.map { it.look } shouldContainExactly listOf(BarLook.Whole, BarLook.NotFinishedYet)
            charts.months.map { it.sums.expense.toDouble() } shouldContainExactly listOf(125.0, 15.0)
        }
    }

    @Test
    fun `a month where all that came in was what an account held says a balance`() {
        // given: an account added in October
        val held = income(bank, 5_000.0, "2026-10-02T10:00:00Z").copy(title = NotBlankTrimmedString.unsafe(AdjustTitle))
        transactions = transactions + held

        // when
        charts(from = "2026-10-01", to = "2026-11-30") {
            // then
            months.map { it.incomeKind } shouldContainExactly listOf(AmountKind.Mixed, AmountKind.Income)
            months.map { it.expensesKind }.distinct() shouldContainExactly listOf(AmountKind.Spending)
        }
    }

    @Test
    fun `past three years it's by year, one with fewer months than twelve part of it`() {
        // given
        transactions = transactions + expense(bank, 70.0, "2023-11-20T10:00:00Z", food)

        // when: 36 months, then 37
        charts(from = "2023-12-01", to = "2026-11-30") { byYear.shouldBeFalse() }
        charts(from = "2023-01-01", to = "2026-11-30") {
            // then
            byYear.shouldBeTrue()
            months.map { it.month.year to it.look } shouldContainExactly listOf(
                2023 to BarLook.PartOf,
                2024 to BarLook.Whole,
                2025 to BarLook.Whole,
                2026 to BarLook.NotFinishedYet,
            )
            months.map { it.sums.expense.toDouble() } shouldContainExactly listOf(70.0, 0.0, 0.0, 140.0)
        }
    }

    @Test
    fun `with nothing paid that counts there's nothing to draw`() {
        // given
        transactions = listOf(upcoming, overdue, flatRent.leftOut())

        // then
        report(ReportScreenEvent.OnFilter(filter())) { charts shouldBe ReportCharts() }
    }

    private fun charts(from: String, to: String, verify: ReportCharts.() -> Unit) {
        val range = FromToTimeRange(Instant.parse("${from}T00:00:00Z"), Instant.parse("${to}T23:59:59Z"))
        val withTransfers = filter(types = TransactionType.entries, period = TimePeriod(fromToRange = range))
        report(ReportScreenEvent.OnFilter(withTransfers)) { charts.verify() }
    }
}
