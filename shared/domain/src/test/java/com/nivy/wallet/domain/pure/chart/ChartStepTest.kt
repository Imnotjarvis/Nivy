package com.nivy.wallet.domain.pure.chart

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDate

class ChartStepTest {

    @Test
    fun `the step follows the period's length, a day to 3 months, a month to 3 years, then a year`() {
        // The last 3 months, and the last 3 years, from November 25.
        chartStep(LocalDate.of(2026, 8, 25)..LocalDate.of(2026, 11, 25)) shouldBe ChartStep.Day
        chartStep(LocalDate.of(2026, 8, 25)..LocalDate.of(2026, 11, 26)) shouldBe ChartStep.Month
        chartStep(LocalDate.of(2023, 11, 25)..LocalDate.of(2026, 11, 25)) shouldBe ChartStep.Month
        chartStep(LocalDate.of(2023, 11, 25)..LocalDate.of(2026, 11, 26)) shouldBe ChartStep.Year
    }

    @Test
    fun `after the first, a longer period's points start each month, or each year`() {
        val days = LocalDate.of(2023, 3, 15)..LocalDate.of(2026, 6, 10)

        chartPoints(LocalDate.of(2026, 3, 15)..LocalDate.of(2026, 6, 10), ChartStep.Month) shouldContainExactly listOf(
            LocalDate.of(2026, 3, 15),
            LocalDate.of(2026, 4, 1),
            LocalDate.of(2026, 5, 1),
            LocalDate.of(2026, 6, 1),
        )
        chartPoints(days, ChartStep.Year) shouldContainExactly listOf(
            LocalDate.of(2023, 3, 15),
            LocalDate.of(2024, 1, 1),
            LocalDate.of(2025, 1, 1),
            LocalDate.of(2026, 1, 1),
        )
    }
}
