package com.nivy.transactions.investment

import com.nivy.transactions.investment.GraphSample.FiveYears
import com.nivy.transactions.investment.GraphSample.LargeLosing
import com.nivy.transactions.investment.GraphSample.TooEarly
import com.nivy.transactions.investment.GraphSample.TwoYears
import com.nivy.transactions.investment.GraphSample.WithCash
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.transactions.investment.HistorySample.period
import com.nivy.ui.testing.LaidOutTest
import com.nivy.wallet.NivyPreview
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import org.junit.Test

/** The graph of an investment's value, on a narrow phone and in the largest text. */
class ValueGraphLayoutTest : LaidOutTest() {
    @Test
    fun `an update held, and another range, move nothing under the graph`() {
        Phones.forEach { (width, textSize) ->
            // The one read the longest is of 2025, with its year.
            val drawn = listOf(null, 0, LargeLosing.updates.lastIndex).map { ValueRange.All to it } +
                listOf(ValueRange.Year, ValueRange.ThreeMonths).map { it to null }
            val places = drawn.map { (range, held) ->
                // when
                panel(width, textSize, LargeLosing, range, held)
                level(Dates)
            }

            // then
            withClue("$width dp wide, text $textSize times as large: $places") { places.distinct() shouldHaveSize 1 }
        }
    }

    @Test
    fun `all of it is whole, and no two of its texts are over one another`() {
        // given: some with their year, around a New Year
        val holidays = ValueRange.Own(period("2025-12-08", "2026-01-24"))
        val drawn = listOf(ValueRange.All, ValueRange.Year, ValueRange.ThreeMonths, TwoYears, TooEarly, holidays)
            .map { LargeLosing to it } + listOf(WithCash, FiveYears).map { it to ValueRange.All }

        listOf(411 to 1f, 360 to 2f).forEach { (width, textSize) ->
            drawn.forEachIndexed { index, (account, range) ->
                // when: with an update held on every other one
                panel(width, textSize, account, range, held = 0.takeIf { index % 2 == 1 })

                // then
                withClue("$width dp wide, text $textSize times as large, $range") {
                    cut().shouldBeEmpty()
                    overlapping().shouldBeEmpty()
                }
            }
        }
    }

    private fun panel(width: Int, textSize: Float, account: ValueHistory, range: ValueRange, held: Int? = null) =
        draw(width, textSize) {
            NivyPreview(timeProvider = Now) { SampleGraph(account, range, held = held) }
        }

    private companion object {
        const val Dates = "Dates"

        /** How wide a phone is, in dp, and how many times as large its text. */
        val Phones = listOf(411 to 1f, 360 to 1f, 360 to 1.3f, 360 to 2f)
    }
}
