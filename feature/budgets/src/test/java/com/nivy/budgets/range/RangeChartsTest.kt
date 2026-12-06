package com.nivy.budgets.range

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.nivy.budgets.buckets.Bucket
import com.nivy.budgets.buckets.bucketColor
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.MediumBlack
import com.nivy.design.system.colors.MediumWhite
import com.nivy.wallet.domain.pure.chart.ChartStep
import io.kotest.matchers.collections.shouldBeUnique
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test
import java.time.LocalDate

/** How a range's bars are placed and named: the month or year a part is, how high the bars go, their greys. */
class RangeChartsTest {
    @After
    fun tearDown() {
        ColorMode.minimal = false
        ColorMode.dark = false
    }

    @Test
    fun `a part is the month its first day belongs to, by the day months start on`() {
        // Months from the 1st: a part cut to start on the 20th is still its month.
        partPoint(part(LocalDate.of(2026, 9, 20)), ChartStep.Month, startDayOfMonth = 1) shouldBe
            LocalDate.of(2026, 9, 1)
        // Months from the 10th: the 10th starts October's, the 5th is still September's.
        partPoint(part(LocalDate.of(2026, 10, 10)), ChartStep.Month, startDayOfMonth = 10) shouldBe
            LocalDate.of(2026, 10, 1)
        partPoint(part(LocalDate.of(2026, 10, 5)), ChartStep.Month, startDayOfMonth = 10) shouldBe
            LocalDate.of(2026, 9, 1)
        // A start day past a month's end is its last day, as the months are counted.
        partPoint(part(LocalDate.of(2026, 2, 28)), ChartStep.Month, startDayOfMonth = 31) shouldBe
            LocalDate.of(2026, 2, 1)
    }

    @Test
    fun `a year's part is the year of its first month`() {
        partPoint(part(LocalDate.of(2024, 3, 15)), ChartStep.Year, startDayOfMonth = 1) shouldBe
            LocalDate.of(2024, 1, 1)
        // January 5th, with months from the 10th, is December's: the year before.
        partPoint(part(LocalDate.of(2024, 1, 5)), ChartStep.Year, startDayOfMonth = 10) shouldBe
            LocalDate.of(2023, 1, 1)
    }

    @Test
    fun `the bars reach a little under the top, and nothing to draw still has a scale`() {
        barsTop(listOf(500.0, 800.0, 200.0)) shouldBeGreaterThan 800.0
        barsTop(listOf(0.0, -40.0)) shouldBe 1.0
        barsTop(emptyList()) shouldBe 1.0
    }

    @Test
    fun `in minimal colors the four buckets are four greys, each standing out from the panels`() {
        ColorMode.minimal = true
        for ((dark, panel) in listOf(false to MediumWhite, true to MediumBlack)) {
            ColorMode.dark = dark
            val colors = Bucket.entries.map { bucketColor(it) }

            colors.shouldBeUnique()
            colors.forEach { contrast(it, panel) shouldBeGreaterThanOrEqual GraphicsContrast }
        }
    }

    private companion object {
        const val GraphicsContrast = 3.0

        fun part(first: LocalDate) = RangePart(
            first = first,
            last = first,
            months = 0.1,
            elapsed = 0.1,
            whole = false,
            salary = 0.0,
            bills = 0.0,
            investments = 0.0,
            setAside = 0.0,
            spent = 0.0,
        )

        fun contrast(a: Color, b: Color): Double {
            val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
            return (light + Lift) / (dark + Lift).toDouble()
        }

        const val Lift = 0.05f
    }
}
