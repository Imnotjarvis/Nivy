package com.nivy.wallet.ui.component

import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.chart.chartPoints
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDate

class BarLabelsTest {

    @Test
    fun `a calendar month's days are numbered a week apart, and its last day`() {
        barLabels(points(day(11, 1)..day(11, 30), ChartStep.Day), ChartStep.Day) shouldBe
            listOf(0, 7, 14, 21, 29).map { it to BarLabel.DayNumber }
    }

    @Test
    fun `other days show the first and the last as dates, and each 1st clear of both ends`() {
        // September to November: October 1st a third in, November 1st two thirds.
        barLabels(points(day(9, 1)..day(11, 30), ChartStep.Day), ChartStep.Day) shouldBe
            listOf(0, 30, 61, 90).map { it to BarLabel.Date }
        // From September 20th: October 1st is too near the start for its date and the first's to fit.
        barLabels(points(day(9, 20)..day(11, 30), ChartStep.Day), ChartStep.Day) shouldBe
            listOf(0, 42, 71).map { it to BarLabel.Date }
        // A month that starts on the 14th isn't a calendar month.
        barLabels(points(day(10, 14)..day(11, 13), ChartStep.Day), ChartStep.Day) shouldBe
            listOf(0, 18, 30).map { it to BarLabel.Date }
    }

    @Test
    fun `up to a year of months shows their names, at most six`() {
        barLabels(points(day(9, 1)..day(12, 31), ChartStep.Month), ChartStep.Month) shouldBe
            (0..3).map { it to BarLabel.MonthName }
        barLabels(points(day(1, 1)..day(12, 31), ChartStep.Month), ChartStep.Month) shouldBe
            listOf(0, 2, 4, 6, 8, 10).map { it to BarLabel.MonthName }
    }

    @Test
    fun `more months show the year under each January`() {
        val days = LocalDate.of(2024, 7, 15)..day(12, 31)

        barLabels(points(days, ChartStep.Month), ChartStep.Month) shouldBe listOf(6, 18).map { it to BarLabel.Year }
    }

    @Test
    fun `years show every one up to six, else every so many`() {
        barLabels(points(LocalDate.of(2022, 3, 1)..day(12, 31), ChartStep.Year), ChartStep.Year) shouldBe
            (0..4).map { it to BarLabel.Year }
        barLabels(points(LocalDate.of(2017, 3, 1)..day(12, 31), ChartStep.Year), ChartStep.Year) shouldBe
            listOf(0, 2, 4, 6, 8).map { it to BarLabel.Year }
    }

    private companion object {
        fun day(month: Int, day: Int): LocalDate = LocalDate.of(2026, month, day)

        fun points(days: ClosedRange<LocalDate>, step: ChartStep) = chartPoints(days, step)
    }
}
