package com.nivy.simulator

import androidx.compose.runtime.Composable
import app.cash.paparazzi.Paparazzi
import com.nivy.simulator.usecase.MonthsAhead
import com.nivy.ui.testing.runComposeTest
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.domain.pure.simulator.LowestSavings
import com.nivy.wallet.domain.pure.simulator.MostMonths
import com.nivy.wallet.domain.pure.simulator.PastMonth
import com.nivy.wallet.domain.pure.simulator.SavingsAhead
import com.nivy.wallet.domain.pure.simulator.SimulatedMonth
import com.nivy.wallet.domain.pure.simulator.UsualMonth
import com.nivy.wallet.domain.pure.simulator.WhatIf
import com.nivy.wallet.domain.pure.simulator.usualMonths
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableList
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.YearMonth
import java.util.Locale
import kotlin.random.Random

/**
 * What the savings' rows and the money pressure's lines say, one fact each, in the app's words: a
 * year from December 2026 whose months bring in 1,980 and usually spend 1,480, with what a
 * simulation adds to that.
 */
class SavingsTextTest {
    @get:Rule
    val paparazzi = Paparazzi()

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `a busier month's row says how low the savings go, and how many months of spending that is`() {
        // given most months spending 1,840 with the simulation
        val threeMonths = projection(spent = 360.0, low = 5_520.0)
        val oneMonth = projection(spent = 360.0, low = 1_840.0)

        // when
        val three = words { busierRow(threeMonths, "EUR") }
        val one = words { busierRow(oneMonth, "EUR") }

        // then
        three shouldBe SavingsRowText("In a busier month", "5,520 EUR", "About 3 months of spending")
        one shouldBe SavingsRowText("In a busier month", "1,840 EUR", "About a month of spending")
    }

    @Test
    fun `a busier month that leaves less than a month of spending says so`() {
        // given
        val projection = projection(spent = 360.0, low = 600.0)

        // when
        val row = words { busierRow(projection, "EUR") }

        // then
        row shouldBe SavingsRowText("In a busier month", "600 EUR", "Less than a month of spending")
    }

    @Test
    fun `a busier month that takes the savings below zero says only how far`() {
        // given
        val projection = projection(spent = 360.0, low = -1_200.0)

        // when
        val row = words { busierRow(projection, "EUR") }

        // then
        row shouldBe SavingsRowText("In a busier month", "-1,200 EUR", note = null)
    }

    @Test
    fun `without the simulation, the row says where the savings end, and how much more or less that is`() {
        // given 360 more spent each month with it, and 360 more coming in
        val more = projection(spent = 360.0, without = 16_090.0)
        val less = projection(spent = 0.0, received = 360.0, without = 6_000.0)

        // when
        val moreRow = words { withoutRow(more, "EUR") }
        val lessRow = words { withoutRow(less, "EUR") }

        // then
        // "by Nov 2027" kept together, for a narrow phone to wrap the name before it
        moreRow shouldBe SavingsRowText("Without it, by\u00A0Nov\u00A02027", "16,090 EUR", "4,320 EUR more")
        lessRow shouldBe SavingsRowText("Without it, by\u00A0Nov\u00A02027", "6,000 EUR", "4,320 EUR less")
    }

    @Test
    fun `without a small expense there's as much more as it costs, whatever the day's draws`() {
        // given a past whose everyday spending goes from 650 to 1,300 a month, and 10 a month to try
        val everyday = listOf(700, 900, 650, 1_000, 720, 690, 840, 710, 1_180, 660, 730, 1_300)
        val past = everyday.mapIndexed { index, amount ->
            PastMonth(YearMonth.of(2026, 1).plusMonths(index.toLong()), income = 2_000.0, everyday = amount.toDouble())
        }
        val first = YearMonth.of(2027, 1)
        val ahead = MonthsAhead(
            first = first,
            months = usualMonths(past, List(60) { first.plusMonths(it.toLong()) }, planned = emptyMap()),
            past = past,
            start = 10_000.0,
            incomeRepeats = false,
        )
        val subscription = listOf(WhatIf.Repeating(10.0, months = 1, from = first))
        fun notes(range: SimulatorRange) = (20_805L..20_814L).mapNotNull { day ->
            project(ahead, subscription, range, Random(day))?.let { words { withoutRow(it, "EUR") }.note }
        }

        // then, on each of ten days
        notes(SimulatorRange.OneYear) shouldBe List(10) { "120 EUR more" }
        notes(SimulatorRange.FiveYears) shouldBe List(10) { "600 EUR more" }
    }

    @Test
    fun `money pressure says what a usual month saves, and not how low the savings go`() {
        // given most months spending 1,840 of the 1,980 in
        val projection = projection(spent = 360.0)

        // when
        val summary = words { savingsSummary(projection, "EUR") }

        // then
        summary shouldBe SavingsSummary("Saving 140.00 EUR a month", note = null)
    }

    @Test
    fun `money pressure says what a usual month takes from the savings, and when they run out, if they do`() {
        // given most months spending 2,340 of the 1,980 in; the savings likely below zero from July
        val lasting = projection(spent = 860.0)
        val runningOut = projection(spent = 860.0, likely = List(12) { 8_000.0 - it * 1_200.0 })

        // when
        val lastingSummary = words { savingsSummary(lasting, "EUR") }
        val runningOutSummary = words { savingsSummary(runningOut, "EUR") }

        // then
        lastingSummary shouldBe SavingsSummary("360.00 EUR a month from savings", note = null)
        runningOutSummary shouldBe SavingsSummary("360.00 EUR a month from savings", "Empty by July 2027")
    }

    // What [text] says, read in the app's resources.
    private fun <T> words(text: @Composable () -> T): T {
        val said = mutableListOf<T>()
        runComposeTest(present = text, context = paparazzi.context) { said += this }
        return said.single()
    }

    // The year with what the simulation [spent] each month on top of the usual 1,480 and [received]: the
    // savings likely [likely] month by month, as low as [low] in a busier month, and [without] it at the end.
    private fun projection(
        spent: Double = 360.0,
        received: Double = 0.0,
        low: Double = 5_520.0,
        likely: List<Double> = List(Months) { 8_160.0 },
        without: Double = 16_090.0,
    ): Projection {
        val months = (0L until Months).map { YearMonth.of(2026, 12).plusMonths(it) }.map { month ->
            val usual = UsualMonth(month, income = 0.0, plannedIncome = 1_980.0, planned = 760.0, everyday = 720.0)
            SimulatedMonth(usual, spent = spent, received = received)
        }
        val lowest = likely.indices.minBy { likely[it] }
        return Projection(
            range = SimulatorRange.OneYear,
            months = months.toImmutableList(),
            most = MostMonths(months.first(), shareBefore = 1_480.0 / 1_980.0),
            savings = SavingsAhead(
                with = likely.map { Band(it - 500.0, it, it + 500.0) },
                without = List(Months) { without },
                lowest = LowestSavings(months[lowest].month, likely[lowest], low),
                backBy = null,
                runs = emptyList(),
            ),
        )
    }

    private companion object {
        const val Months = 12
    }
}
