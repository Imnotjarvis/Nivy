package com.nivy.insights.answer

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.data.insights.SavedFigure
import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedTotals
import com.nivy.domain.usecase.insights.FigureValue
import com.nivy.insights.InsightsSample
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** The totals an answer is written from: those that were sent, and what's kept of them, which writes it the same. */
class TotalsTest {
    @Before
    fun setUp() {
        // Amounts as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    @After
    fun restoreFormat() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    private val sent = SentTotals(InsightsSample.Payload)

    // What's kept of the totals sent with the [ids] an answer used, written and read as the phone does.
    private fun kept(vararg ids: String): Totals {
        val figures = ids.associateWith { checkNotNull(sent.lookup(it)).toSaved() }
        val saved = SavedTotals(
            id = "an id",
            grouping = "month",
            currency = sent.currency,
            today = sent.today,
            monthStartDay = sent.monthStartDay,
            figures = figures,
            names = sent.numberedNames,
        )
        return KeptTotals(Json.decodeFromString(Json.encodeToString(SavedTotals.serializer(), saved)))
    }

    private fun Totals.write(inside: String) =
        PlaceholderWriter(this, TypedNumbers(listOf("Is 300 enough?"))).write(inside)

    @Test
    fun `what's kept of a figure is its value and what it measures, or its words`() {
        fun saved(id: String) = sent.lookup(id)?.toSaved()

        saved("c.1.avg") shouldBe SavedFigure(750.0, SavedMeasure.Amount)
        saved("purchases.2026-11") shouldBe SavedFigure(62.0, SavedMeasure.Count)
        saved("savedShare.2026-11")?.measure shouldBe SavedMeasure.Share
        saved("2026-11") shouldBe SavedFigure(text = "November")
        saved("c.9.avg").shouldBeNull()
    }

    @Test
    fun `a figure and a formula are written the same from what's kept`() {
        val ids = arrayOf(
            "c.1.avg",
            "c.3.2026-11",
            "c.3.2026-10",
            "savedShare.2026-11",
            "purchases.2026-11",
            "habits.biggest.day",
        )
        val kept = kept(*ids)

        ids.forEach { id -> kept.write(id) shouldBe sent.write(id) }
        listOf("calc:c.3.2026-11-c.3.2026-10", "calcPct:c.3.2026-11/c.1.avg", "calcCount:300/c.1.avg").forEach {
            kept.write(it) shouldBe sent.write(it)
        }
        kept.write("calc:c.3.2026-11-c.3.2026-10") shouldBe "144.00\u00A0EUR"
        kept.currency to kept.today shouldBe ("EUR" to InsightsSample.Today)
        kept.monthStartDay shouldBe 1
    }

    @Test
    fun `the months the balance lasts are kept as a number, written in the format chosen now`() {
        // given: 8,450.00 over the 1,808.26 a month of the last three
        AppNumberFormat.chosen = NumberDisplayFormat.POINT
        val kept = kept("balance.monthsCovered")
        val months = kept.lookup("balance.monthsCovered")

        // then
        months shouldBe sent.lookup("balance.monthsCovered")
        months.shouldBeInstanceOf<FigureValue.Tenths>()
        kept.write("balance.monthsCovered") shouldBe "4.7"
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA
        kept.write("balance.monthsCovered") shouldBe "4,7"
        // and it's no value for a formula, as it's sent as text
        kept.write("calcCount:balance.monthsCovered*2").shouldBeNull()
    }

    @Test
    fun `an id that wasn't used stands for nothing in what's kept`() {
        val kept = kept("c.3.2026-11")

        kept.lookup("c.3.2026-10").shouldBeNull()
        kept.write("c.3.2026-10").shouldBeNull()
        kept.write("calc:c.3.2026-11-c.3.2026-10").shouldBeNull()
        kept.lookup("c.3.2026-11-c.3.2026-10").shouldBeNull()
    }

    @Test
    fun `a name with a number is one in what's kept too`() {
        val payload = InsightsSample.Payload.run {
            copy(categories = categories.map { if (it.id == "c.2") it.copy(name = "Lidl 24") else it })
        }
        val names = SentTotals(payload).numberedNames
        val kept = SavedTotals("an id", "month", "EUR", payload.today, monthStartDay = 1, names = names)

        // the dates in the sample are names too, the longest first
        names shouldBe listOf("Lidl 24", "Nov 28", "Nov 17", "Dec 31", "Dec 28")
        KeptTotals(kept).numberedNames shouldBe names
        PlaceholderWriter(KeptTotals(kept), TypedNumbers(emptyList())).run {
            allows("Lidl 24 was the most") shouldBe true
            allows("Lidl 25 was the most") shouldBe false
        }
    }
}
