package com.nivy.report

import com.nivy.reports.ReportScreenState
import com.nivy.reports.UI
import com.nivy.reports.usecase.ReportCharts
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.pure.split.CategorySpend
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldContainInOrder
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.collections.shouldNotContainAnyOf
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test

/** What a report's charts say, and which of the two there are to choose from. */
class ReportChartsPanelTest : HiddenAmountsTest() {
    @Test
    fun `it opens by category, and by month the income and the expenses of the last month are said`() {
        // when
        draw(ReportSample.Results)

        // then
        flow() shouldBe "Income 2,500.00 EUR splits into Home 1,200.00 EUR, Pets 145.26 EUR, Groceries 86.40 EUR, " +
            "Cash flow 1,068.34 EUR"
        said shouldContain "Home took the most, 48.0% of income"

        // when
        draw(ReportSample.Results, tap("By month"))

        // then
        flow() shouldBe null
        said.shouldContainInOrder("December cost the most", "In December", "0.00 EUR in", "1,286.40 EUR out")
    }

    @Test
    fun `what was transferred out is a stream of its own, beside the page's cash flow`() {
        // given: with transfers in the totals or not
        listOf(ReportSample.WithTransfer, ReportSample.TransfersCounted).forEach { state ->
            // when
            draw(state)

            // then
            flow() shouldBe "Income 2,500.00 EUR splits into Home 1,200.00 EUR, Pets 145.26 EUR, " +
                "Account transfers 300.00 EUR, Cash flow 854.74 EUR"
        }
    }

    @Test
    fun `moved between the report's own accounts, money doesn't count as going anywhere`() {
        // given: 300.00 EUR out of one of them and into the other, which the totals don't count
        draw(ReportSample.Results.copy(transfersIn = 300.0, transfersOut = 300.0))

        // then
        flow() shouldBe "Income 2,500.00 EUR splits into Home 1,200.00 EUR, Pets 145.26 EUR, Groceries 86.40 EUR, " +
            "Cash flow 1,068.34 EUR"
    }

    @Test
    fun `with nothing left of the income, it still starts from it`() {
        // given: what's left moved to an account outside the report
        draw(ReportSample.Results.copy(balance = 0.0, transfersOut = 1_068.34))

        // then
        flow() shouldBe "Income 2,500.00 EUR splits into Home 1,200.00 EUR, Pets 145.26 EUR, Groceries 86.40 EUR, " +
            "Account transfers 1,068.34 EUR"
    }

    @Test
    fun `the months count the transfers as the totals do`() {
        draw(ReportSample.WithTransfer, tap("By month"))
        said shouldContain "1,200.00 EUR out"

        draw(ReportSample.TransfersCounted, tap("By month"))
        said shouldContain "1,500.00 EUR out"
    }

    @Test
    fun `it starts from the expenses where they're more, or where transfers brought in what isn't counted`() {
        // given: 500.00 EUR in, or 500.00 EUR transferred in besides
        val more = ReportSample.Results.copy(income = 500.0, balance = -931.66)
        val transferredIn = ReportSample.Results.copy(balance = 1_568.34, transfersIn = 500.0)

        listOf(more, transferredIn).forEach { state ->
            // when
            draw(state)

            // then
            flow() shouldBe "Expenses 1,431.66 EUR splits into Home 1,200.00 EUR, Pets 145.26 EUR, Groceries 86.40 EUR"
            said shouldContain "Home took the most, 83.8% of expenses"
        }
    }

    @Test
    fun `past six categories the smallest are together`() {
        // given: 7.00 EUR of the first one down to 1.00 EUR of the last
        val categories = (7 downTo 1).map { CategorySpend("No. $it", it.toDouble()) }.toImmutableList()

        // when
        draw(ReportSample.Results.copy(balance = 2_472.0, expenses = 28.0, charts = ReportCharts(categories)))

        // then
        flow() shouldBe "Income 2,500.00 EUR splits into No. 7 7.00 EUR, No. 6 6.00 EUR, No. 5 5.00 EUR, " +
            "No. 4 4.00 EUR, No. 3 3.00 EUR, Others 3.00 EUR, Cash flow 2,472.00 EUR"
    }

    @Test
    fun `with one of them there's no switch, and with neither no panel`() {
        // one category
        draw(ReportSample.OneCategory)
        said shouldContainAll listOf("By month", "November cost the most")
        said shouldNotContain "By category"

        // one month
        val charts = ReportSample.Results.charts
        draw(ReportSample.Results.copy(charts = charts.copy(months = charts.months.takeLast(1).toImmutableList())))
        said shouldContainAll listOf("By category", "Home took the most, 48.0% of income")
        said shouldNotContain "By month"

        // the rent alone
        draw(ReportSample.Narrowed)
        said.shouldNotContainAnyOf("By category", "By month")
    }

    // What the flow chart reads to TalkBack, its no-break spaces written as spaces.
    private fun flow(): String? = said.find { "splits into" in it }?.replace('\u00A0', ' ')

    private fun draw(state: ReportScreenState, vararg steps: () -> Unit) = tapThrough(*steps) {
        NivyPreview(timeProvider = ReportSample.December14) { UI(state = state) }
    }
}
