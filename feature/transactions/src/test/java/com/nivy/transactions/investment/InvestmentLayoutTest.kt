package com.nivy.transactions.investment

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import com.nivy.transactions.investment.GraphSample.FiveYears
import com.nivy.transactions.investment.GraphSample.LargeLosing
import com.nivy.transactions.investment.GraphSample.TooEarly
import com.nivy.transactions.investment.GraphSample.TwoYears
import com.nivy.transactions.investment.GraphSample.WithCash
import com.nivy.transactions.investment.GraphSample.entries
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.transactions.investment.HistorySample.Utc
import com.nivy.transactions.investment.HistorySample.period
import com.nivy.transactions.valueEntries
import com.nivy.ui.testing.LaidOutTest
import com.nivy.wallet.NivyPreview
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import org.junit.Test

/** The parts of an investment's page, on a narrow phone and in the largest text. */
class InvestmentLayoutTest : LaidOutTest() {
    @Test
    fun `an update held, and another range, move nothing under the graph`() {
        // The one read the longest is of 2025, with its year.
        val drawn = listOf(null, 0, LargeLosing.updates.lastIndex).map { ValueRange.All to it } +
            listOf(ValueRange.Year, ValueRange.ThreeMonths).map { it to null }

        onEachPhone { page ->
            drawn.map { (range, held) ->
                page { SampleGraph(LargeLosing, range, held) }
                level("Dates")
            }.distinct() shouldHaveSize 1
        }
    }

    @Test
    fun `the graph is whole, and no two of its texts are over one another`() {
        // given: some with their year, around a New Year
        val holidays = ValueRange.Own(period("2025-12-08", "2026-01-24"))

        listOf(ValueRange.All, ValueRange.Year, ValueRange.ThreeMonths, TwoYears, TooEarly, holidays)
            .map { LargeLosing to it }
            .plus(listOf(WithCash, FiveYears).map { it to ValueRange.All })
            .forEachIndexed { index, (account, range) ->
                // with an update held on every other one
                isWhole { SampleGraph(account, range, held = 0.takeIf { index % 2 == 1 }) }
            }
    }

    @Test
    fun `so are the years`() =
        listOf(YearsSample.EachYear, YearsSample.Joined, YearsSample.Stopped, YearsSample.LargeYears).forEach {
            isWhole { YearReturnsPanel(it.yearReturns(Utc), "EUR") }
        }

    @Test
    fun `so are the updates`() =
        listOf(YearsSample.FiveUpdates, YearsSample.LargeUpdates, LargeLosing).forEach {
            isWhole { LazyColumn { valueEntries(it.entries(), "EUR", whole = false, onShowAll = {}, onOpen = {}) } }
        }

    private fun isWhole(part: @Composable () -> Unit) = onEachPhone { page ->
        page(part)
        cut().shouldBeEmpty()
        overlapping().shouldBeEmpty()
    }

    // Checks each phone, a page that draws what it's given: so wide in dp, its text so many times as large.
    private fun onEachPhone(check: (page: (@Composable () -> Unit) -> Unit) -> Unit) =
        listOf(411 to 1f, 360 to 1f, 360 to 1.3f, 360 to 2f).forEach { (width, textSize) ->
            withClue("$width dp wide, text $textSize times as large") {
                check { part -> draw(width, textSize) { NivyPreview(timeProvider = Now) { part() } } }
            }
        }
}
