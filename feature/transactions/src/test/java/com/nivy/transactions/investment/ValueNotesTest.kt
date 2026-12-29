package com.nivy.transactions.investment

import androidx.compose.runtime.Composable
import com.nivy.base.model.AmountGroup
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.transactions.investment.HistorySample.at
import com.nivy.transactions.investment.HistorySample.history
import com.nivy.transactions.investment.HistorySample.move
import com.nivy.transactions.investment.HistorySample.period
import com.nivy.transactions.investment.HistorySample.update
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.wordsOn
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Rule
import org.junit.Test

/** What's said under an investment's graph, and of an update a finger holds, as of November 24, 2026. */
class ValueNotesTest {
    @get:Rule
    val paparazzi = measuringPaparazzi {}

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
    }

    @Test
    fun `over all of it, what it returned a year, a loss without a minus, and how little it was under one percent`() {
        fun yearly(rate: Double) = said(ValueFinding.Yearly(rate, asOf = at("2026-11-20")))
        val how = listOf("Counts how long each transfer was invested")

        yearly(0.0712) shouldBe ValueNotes("About 7% return a year, as of Nov 20", loss = false, how)
        yearly(-0.0381) shouldBe ValueNotes("About 4% lost a year, as of Nov 20", loss = true, how)
        yearly(0.005) shouldBe ValueNotes("About 1% return a year, as of Nov 20", loss = false, how)
        yearly(0.0049) shouldBe ValueNotes("Under 1% return a year, as of Nov 20", loss = false, how)
        yearly(-0.0049) shouldBe ValueNotes("Under 1% lost a year, as of Nov 20", loss = true, how)
        yearly(0.0) shouldBe ValueNotes("Under 1% return a year, as of Nov 20", loss = false, how)
    }

    @Test
    fun `over a part of it, what it gained since, and what was invested or taken out meanwhile`() {
        said(gained(312.4, invested = 600.0)) shouldBe
            ValueNotes("312.40 EUR gained since Nov 14", loss = false, listOf("600.00 EUR invested since then"))
        said(gained(-75.0, invested = -250.0)) shouldBe
            ValueNotes("75.00 EUR lost since Nov 14", loss = true, listOf("250.00 EUR taken out since then"))
        // Nothing moved, and nothing was gained, to the cent.
        said(gained(0.0, invested = 0.0)) shouldBe ValueNotes("0.00 EUR gained since Nov 14", loss = false, emptyList())
        said(gained(-0.004, invested = 0.004)) shouldBe
            ValueNotes("0.00 EUR gained since Nov 14", loss = false, emptyList())
    }

    @Test
    fun `with later updates it says until when`() {
        said(gained(312.4, invested = 600.0, until = "2026-11-20")) shouldBe ValueNotes(
            "312.40 EUR gained from Nov 14 to Nov 20",
            loss = false,
            listOf("600.00 EUR invested in between"),
        )
        said(gained(-75.0, invested = -250.0, since = "2025-12-30", until = "2026-11-20")) shouldBe ValueNotes(
            "75.00 EUR lost from Dec 30, 2025 to Nov 20",
            loss = true,
            listOf("250.00 EUR taken out in between"),
        )
    }

    @Test
    fun `without two updates there's no gain to count, and it says why`() {
        val why = listOf("It takes two to count a gain")

        said(ValueFinding.TooFew(updates = 0)) shouldBe
            ValueNotes("No value updates in this period", loss = false, why)
        said(ValueFinding.TooFew(updates = 1)) shouldBe
            ValueNotes("Only one value update in this period", loss = false, why)
    }

    @Test
    fun `it says why a line is dotted, only where one is`() {
        // given: valued in February, then not until September
        val history = history(
            moves = listOf(move("2026-01-10", 1_000.0)),
            updates = listOf(
                update("2026-02-01", 1_010.0),
                update("2026-09-10", 1_090.0),
                update("2026-11-20", 1_120.0),
            ),
        )
        val dotted = "Dotted where no update came for 6 months"

        // then
        (dotted in said(history.over(ValueRange.All)).more) shouldBe true
        (dotted in said(history.over(ValueRange.Own(period("2026-09-20", "2026-11-24")))).more) shouldBe false
    }

    @Test
    fun `with all amounts hidden they read as asterisks, and with only some no gain is told`() {
        // given: three months, dotted as they start
        val shown = GraphSample.Gaining.over(ValueRange.All)
        val gained = shown.copy(finding = gained(312.4, invested = 600.0))
        val dotted = "Dotted where no update came for 6 months"

        // then
        hiding(AmountGroup.All) { said(gained) } shouldBe ValueNotes(
            "**** EUR gained since Nov 14",
            loss = false,
            listOf("**** EUR invested since then", dotted),
        )
        AmountGroup.entries.forEach { group ->
            hiding(setOf(group)) { said(gained) } shouldBe ValueNotes(null, loss = false, listOf(dotted))
            hiding(setOf(group)) { said(shown) } shouldBe ValueNotes(null, loss = false, listOf(dotted))
            // It says nothing of an amount.
            hiding(setOf(group)) { said(ValueFinding.TooFew(updates = 1)) }.finding shouldBe
                "Only one value update in this period"
        }
    }

    @Test
    fun `an update held reads its day, all the account was worth, and what it had returned`() {
        fun read(gain: Double, invested: Double) = say {
            updateReading(GraphUpdate(0, at("2026-11-14"), total = 1_250.0, gain, invested), "EUR")
        }

        read(gain = 50.0, invested = 1_200.0) shouldBe
            UpdateReading("Nov 14", "1,250.00 EUR", percent = "+4.2%", loss = false)
        read(gain = -50.0, invested = 1_300.0) shouldBe
            UpdateReading("Nov 14", "1,250.00 EUR", percent = "-3.8%", loss = true)
        // All of it taken out before: there's nothing it returned on.
        read(gain = 1_250.0, invested = 0.0).percent shouldBe null

        // The percentage tells nothing of hidden amounts, but beside one that shows.
        hiding(AmountGroup.All) { read(gain = 50.0, invested = 1_200.0) } shouldBe
            UpdateReading("Nov 14", "**** EUR", percent = "+4.2%", loss = false)
        AmountGroup.entries.forEach { group ->
            hiding(setOf(group)) { read(gain = 50.0, invested = 1_200.0) }.percent shouldBe null
        }
    }

    @Test
    fun `the longest reading is as long as any, in each of its parts`() {
        // given
        val updates = GraphSample.FiveYears.graph(
            GraphSample.FiveYears.updates.first().time,
            GraphSample.FiveYears.now,
            currency = null,
        ).updates

        // when
        val longest = say { longestReading(updates, "EUR") }!!

        // then
        say { updates.map { updateReading(it, "EUR") } }.forEach { reading ->
            (reading.day.length <= longest.day.length) shouldBe true
            (reading.amount.length <= longest.amount.length) shouldBe true
            (reading.percent.orEmpty().length <= longest.percent.orEmpty().length) shouldBe true
        }
        say { longestReading(emptyList(), "EUR") } shouldBe null
    }

    private fun gained(amount: Double, invested: Double, since: String = "2026-11-14", until: String? = null) =
        ValueFinding.Gained(amount, since = at(since), until = until?.let(::at), invested = invested)

    // Of a finding alone, of a graph with nothing dotted.
    private fun said(finding: ValueFinding): ValueNotes =
        said(GraphSample.Gaining.over(ValueRange.Year).copy(finding = finding))

    private fun said(shown: RangeShown): ValueNotes = say { valueNotes(shown, "EUR") }.run {
        copy(finding = finding?.withSpaces(), more = more.map { it.withSpaces() })
    }

    private fun <T> say(text: @Composable () -> T): T =
        wordsOn(Now, paparazzi.context, text)

    // An amount and a date aren't broken over two lines.
    private fun String.withSpaces() = replace('\u00A0', ' ')

    private fun <T> hiding(groups: Set<AmountGroup>, read: () -> T): T {
        AmountPrivacy.groups = groups
        AmountPrivacy.hidden = true
        return read().also { showAmounts() }
    }
}
