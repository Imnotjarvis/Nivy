package com.nivy.reports.trends

import androidx.compose.foundation.layout.Column
import com.nivy.data.model.SimulationId
import com.nivy.domain.usecase.simulator.SimulationSummary
import com.nivy.ui.testing.LaidOutTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountKind
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import org.junit.Test
import java.time.YearMonth
import java.util.UUID

/** Trends' rows with long names and amounts in the thousands, on a narrow phone and in larger text. */
class TrendsRowsLayoutTest : LaidOutTest() {
    @Test
    fun `no name and no note is cut`() {
        // given
        val since = YearMonth.of(2026, 5)
        val name = NameAndColor("Eating out with friends", color = 0)
        val months = List(6) { 1_310.0 } + List(5) { 1_130.0 }
        val shifts = listOf(
            ShiftRow(name, since, months, before = 1_310.0, after = 1_130.0, at = 4),
            ShiftRow(name, since, months, before = 1_310.0, after = 2_500.0, perMonth = 118.0),
        )
        val simulation = SimulationSummary(
            id = SimulationId(UUID(0, 1)),
            name = "New kitchen with a loan",
            pressure = null,
            yearChange = -12_983.76,
        )

        listOf(411 to 1f, 360 to 1f, 360 to 1.3f).forEach { (width, textSize) ->
            // when
            draw(width, textSize) {
                NivyPreview(timeProvider = TrendsSample.November9) {
                    Column {
                        ShiftsPanel(shifts, currency = "EUR", kind = AmountKind.Spending)
                        WhatIfPanel(listOf(simulation), currency = "EUR", onOpen = {})
                        ChangesPanel(TrendsSample.Detail.changes, TrendsSample.Detail.months.last().period, "EUR") {}
                    }
                }
            }

            // then
            withClue("$width dp wide, text $textSize times as large") { cut().shouldBeEmpty() }
        }
    }
}
