package com.nivy.transactions.investment

import androidx.compose.runtime.Composable
import com.nivy.base.model.AmountGroup
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.transactions.investment.HistorySample.at
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.wordsOn
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Locale

/** What's said under an investment's graph, and of an update a finger holds, as of November 24, 2026. */
class ValueNotesTest {
    @get:Rule
    val paparazzi = measuringPaparazzi {}

    @Before
    fun setUp() = Locale.setDefault(Locale.US)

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
    }

    @Test
    fun `over a part of it, what it gained since, and what was invested or taken out meanwhile`() {
        said(gained(312.4, invested = 600.0)) shouldBe
            ValueNotes("312.40 EUR gained since Nov 14", loss = false, listOf("600.00 EUR invested since then"))
        said(gained(-75.0, invested = -250.0)) shouldBe
            ValueNotes("75.00 EUR lost since Nov 14", loss = true, listOf("250.00 EUR taken out since then"))
        // Nothing moved, and nothing was gained, to the cent.
        said(gained(-0.004, invested = 0.004)) shouldBe
            ValueNotes("0.00 EUR gained since Nov 14", loss = false, emptyList())
    }

    @Test
    fun `with later updates it says until when`() {
        said(gained(312.4, invested = 600.0, since = "2026-10-18", until = "2026-11-14")) shouldBe ValueNotes(
            "312.40 EUR gained from Oct 18 to Nov 14",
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
    fun `it says why a line is dotted, and with only some amounts hidden that alone, not the gain`() {
        // given
        val shown = GraphSample.Gaining.over(ValueRange.All)
        val gained = shown.copy(finding = gained(312.4, invested = 600.0))
        val dotted = "Dotted where no update came for 6 months"

        // then
        said(shown).more shouldBe listOf("Counts how long each transfer was invested", dotted)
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
            updateReading(GraphUpdate(at("2026-11-14"), total = 1_250.0, gain, invested), "EUR").text
        }

        // the day and the amount each stay on a line
        read(gain = 50.0, invested = 1_200.0) shouldBe "Nov\u00A014 · 1,250.00\u00A0EUR · +4.2%"
        read(gain = -50.0, invested = 1_300.0) shouldBe "Nov\u00A014 · 1,250.00\u00A0EUR · -3.8%"
        // All of it taken out before: there's nothing it returned on.
        read(gain = 1_250.0, invested = 0.0) shouldBe "Nov\u00A014 · 1,250.00\u00A0EUR"

        // The percentage tells nothing of hidden amounts, but beside one that shows.
        hiding(AmountGroup.All) { read(gain = 50.0, invested = 1_200.0) } shouldBe "Nov\u00A014 · ****\u00A0EUR · +4.2%"
        AmountGroup.entries.forEach { group ->
            ("%" in hiding(setOf(group)) { read(gain = 50.0, invested = 1_200.0) }) shouldBe false
        }
    }

    @Test
    fun `the longest reading is as long as any, in each of its parts`() {
        val updates = listOf(
            GraphUpdate(at("2026-11-04"), total = 11_250.0, gain = 50.0, invested = 11_200.0),
            GraphUpdate(at("2025-11-14"), total = 1_250.0, gain = 250.0, invested = 1_000.0),
        )

        say { longestReading(updates, "EUR").text } shouldBe "Nov\u00A014,\u00A02025 · 11,250.00\u00A0EUR · +25.0%"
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
