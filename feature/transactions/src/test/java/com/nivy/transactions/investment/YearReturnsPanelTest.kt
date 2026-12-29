package com.nivy.transactions.investment

import androidx.compose.runtime.Composable
import com.nivy.base.model.AmountGroup
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.transactions.investment.HistorySample.Utc
import com.nivy.ui.testing.wordsOn
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDate

/** An investment's return by year as its page has it. The returns were worked out apart from the code. */
class YearReturnsPanelTest : RowsReadTest() {

    @Test
    fun `each year reads as one, with its return and what it gained, and nothing under them`() {
        rows(YearsSample.EachYear) shouldBe listOf(
            "Return by year",
            "2026 so far | +7.6% | 861.90 EUR gained",
            "2025 | +4.3% | 398.20 EUR gained",
            "2024 | +11.1% | 743.15 EUR gained",
            "2023 | +14.3% | 612.30 EUR gained",
            "2022 | -10.0% | 284.60 EUR lost",
        )
    }

    @Test
    fun `years told together have a return a year, and say which had no update near its end`() {
        rows(YearsSample.Joined) shouldBe listOf(
            "Return by year",
            "2025 and 2026 so far | -4.2% a year | 620.25 EUR lost | " +
                "No update near the end of 2025 to tell them apart",
            "2022 to 2024 | +4.8% a year | 640.50 EUR gained | " +
                "No update near the end of 2022 or 2023 to tell them apart",
            "2021 | +4.7% | 90.00 EUR gained",
        )
    }

    @Test
    fun `a year with nothing gained has no sign, and one that updates stopped in says up to when`() {
        rows(YearsSample.Stopped) shouldBe listOf(
            "Return by year",
            "Up to Jun 14, 2025 | +6.2% | 62.00 EUR gained",
            "2024 | 0.0% | 0.00 EUR gained",
        )
    }

    @Test
    fun `with all amounts hidden, the returns stay, and what was gained or lost`() {
        rows(YearsSample.EachYear, hiding = AmountGroup.All) shouldBe listOf(
            "Return by year",
            "2026 so far | +7.6% | **** EUR gained",
            "2025 | +4.3% | **** EUR gained",
            "2024 | +11.1% | **** EUR gained",
            "2023 | +14.3% | **** EUR gained",
            "2022 | -10.0% | **** EUR lost",
        )
    }

    @Test
    fun `years are named by the first and the last of them, and by how far the last one goes`() {
        named(2022..2023) shouldBe "2022 and 2023"
        named(2023..2026, running = true) shouldBe "2023 to 2026 so far"
        named(2024..2025, upTo = "2025-06-14") shouldBe "2024 to Jun 14, 2025"
    }

    @Test
    fun `the years nothing tells apart are all named`() {
        said { notesOf(year(2022..2025), "EUR") } shouldBe
            listOf("0.00 EUR gained", "No update near the end of 2022, 2023 or 2024 to tell them apart")
    }

    @Test
    fun `a return is to a tenth of a percent, without a sign where that's none, and none without money in`() {
        fun returned(rate: Double?, yearly: Boolean = false) =
            said { listOf(returnOf(year(2025..2025).copy(returned = rate, yearly = yearly))) }.single()

        returned(0.0763) shouldBe "+7.6%"
        returned(0.048, yearly = true) shouldBe "+4.8% a year"
        returned(-0.0004) shouldBe "0.0%"
        returned(null) shouldBe null
        // Less than half a cent isn't a loss.
        said { notesOf(year(2025..2025).copy(gained = -0.004), "EUR") } shouldBe listOf("0.00 EUR gained")
    }

    @Test
    fun `the bars are on one scale with zero in it, a loss's to its left, each long enough to see`() {
        fun bar(returned: Double, vararg others: Double) =
            returnBar(returned, others.toList() + returned, width = 100f, atLeast = 3f)

        // zero a quarter of the way along, or at an end
        bar(0.3, -0.1) shouldBe 25f..100f
        bar(-0.1, 0.3) shouldBe 0f..25f
        bar(0.1, 0.2) shouldBe 0f..50f
        bar(-0.1, -0.2) shouldBe 50f..100f
        // too little to see, still inside beside a far larger one
        bar(0.0) shouldBe 0f..3f
        bar(0.0001, -0.3, 0.1) shouldBe 75f..78f
        bar(0.0, -0.2) shouldBe 97f..100f
        bar(-0.0001, 0.3) shouldBe 0f..3f
    }

    private fun rows(account: ValueHistory, hiding: Set<AmountGroup>? = null) =
        rowsOf(hiding) { YearReturnsPanel(account.yearReturns(Utc), "EUR") }

    private fun named(years: IntRange, running: Boolean = false, upTo: String? = null): String = said {
        listOf(nameOf(year(years).copy(running = running, upTo = upTo?.let(LocalDate::parse))))
    }.single().orEmpty()

    private fun said(texts: @Composable () -> List<String?>): List<String?> =
        wordsOn(Now, paparazzi.context, texts).map { it?.replace('\u00A0', ' ') }

    private fun year(years: IntRange) = YearReturn(
        first = years.first,
        last = years.last,
        running = false,
        upTo = null,
        gained = 0.0,
        returned = 0.0,
        yearly = false,
    )
}
