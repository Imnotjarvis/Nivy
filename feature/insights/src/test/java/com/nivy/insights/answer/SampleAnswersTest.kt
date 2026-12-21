package com.nivy.insights.answer

import com.nivy.data.insights.SavedBucket
import com.nivy.data.insights.SavedBudget
import com.nivy.data.insights.SavedFact
import com.nivy.data.insights.SavedItem
import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedPanel
import com.nivy.data.insights.SavedSeries
import com.nivy.data.insights.SavedSplit
import com.nivy.data.insights.SavedSplitParts
import com.nivy.insights.InsightsSample
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Test
import java.util.Locale

/**
 * The panels of the answers the pictures show, read from what a model writes over [InsightsSample]'s
 * payload, as the page reads them: each figure checked against one worked out by hand.
 */
class SampleAnswersTest {
    @Before
    fun setUp() {
        // Amounts and shares as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `the answer about setting aside 40 percent has the split as asked, and what's saved against it`() {
        // By hand: 40% of 2,400.00 is 960.00, which leaves 2,400.00 less 900.00 of bills, 100.00 of
        // investments and the 960.00, 440.00, and that less the 573.16 spent, 133.16 below zero.
        // Saved over August to November: 517.68, 997.43, 670.44 and 357.34, 635.72 a month on
        // average, 66.2% of the 960.00.
        val answer = InsightsSample.Answer

        // then
        answer.panels shouldBe listOf(
            SavedPanel(
                kind = "split",
                title = "Salary split with 40% set aside",
                finding = "Setting aside 40% leaves 440.00\u00A0EUR of spending money this month",
                notes = listOf("573.16\u00A0EUR already spent by choice this month"),
                split = SavedSplit(
                    now = SavedSplitParts(
                        salary = eur(2_400.0, "2,400.00"),
                        bills = eur(900.0, "900.00"),
                        investments = eur(100.0, "100.00"),
                        setAside = eur(240.0, "240.00"),
                        spendingMoney = eur(1_160.0, "1,160.00"),
                        left = eur(586.84, "586.84"),
                    ),
                    asked = SavedSplitParts(
                        salary = eur(2_400.0, "2,400.00"),
                        bills = eur(900.0, "900.00"),
                        investments = eur(100.0, "100.00"),
                        setAside = eur(960.0, "960.00"),
                        spendingMoney = eur(440.0, "440.00"),
                        left = eur(-133.16, "-133.16"),
                    ),
                ),
                rate = 0.4,
            ),
            SavedPanel(
                kind = "progress",
                title = "Saved against 40% of the salary",
                finding = "You saved 66.2% of what 40% of your salary comes to",
                notes = listOf("On average over the 4 finished months"),
                items = listOf(SavedItem("Saved a month on average", eur(635.72, "635.72"), "")),
                against = eur(960.0, "960.00"),
            ),
        )
        answer.currency shouldBe "EUR"
    }

    @Test
    fun `the answer about spending holds the figures its payload works out to`() {
        // By hand: spending rose from 1,729.56 in October to 2,042.66 in November, by 313.10, all of
        // it by choice, 919.56 to 1,232.66, fixed spending 810.00 both months. Shopping rose from
        // 281.00 to 425.00, by 144.00, 46.0% of the rise, and was 20.8% of November's spending.
        val answer = InsightsSample.SpendingAnswer

        // then
        answer.facts shouldBe listOf(
            SavedFact(
                "Spending rose by 313.10\u00A0EUR from October to November",
                listOf("2,042.66\u00A0EUR in November"),
            ),
            SavedFact("All of the rise was spending by choice", listOf("Fixed spending stayed at 810.00\u00A0EUR")),
            SavedFact("Shopping made up 46.0% of the rise in spending", listOf("20.8% of spending in November")),
        )
        answer.currency shouldBe "EUR"
    }

    @Test
    fun `the answer about spending draws the months, what changed and where it went`() {
        // By hand: spending over August to November, 1,882.32, 1,652.57, 1,729.56 and 2,042.66, is
        // 1,826.78 a month; in November rent 750.00, shopping 425.00 and groceries 332.50, of
        // 2,042.66, shopping 20.8%.
        val panels = InsightsSample.SpendingAnswer.panels

        // then
        panels.take(3) shouldBe listOf(
            SavedPanel(
                kind = "bars",
                title = "Spending by month",
                finding = "Spending was highest in November, at 2,042.66\u00A0EUR",
                notes = listOf("1,826.78\u00A0EUR a month on average over the 4 finished months"),
                buckets = Months,
                series = listOf(
                    SavedSeries(
                        "spending",
                        SavedMeasure.Amount,
                        listOf(1_120.4, 1_882.32, 1_652.57, 1_729.56, 2_042.66, 1_493.16),
                    ),
                ),
                highlight = 4,
            ),
            SavedPanel(
                kind = "rows",
                title = "What changed from October to November",
                finding = "Spending by choice rose as much as spending did",
                notes = emptyList(),
                items = listOf(
                    SavedItem("Spending by choice", eur(313.1, "313.10"), "1,232.66\u00A0EUR in November"),
                    SavedItem("Shopping", eur(144.0, "144.00"), "46.0% of the rise in spending"),
                    SavedItem("Fixed spending", eur(0.0, "0.00"), "810.00\u00A0EUR in November"),
                ),
            ),
            SavedPanel(
                kind = "shares",
                title = "Where November's spending went",
                finding = "Shopping took 20.8% of spending in November",
                notes = emptyList(),
                items = listOf(
                    SavedItem("Rent", eur(750.0, "750.00"), ""),
                    SavedItem("Shopping", eur(425.0, "425.00"), ""),
                    SavedItem("Groceries", eur(332.5, "332.50"), ""),
                ),
                highlight = 1,
                against = eur(2_042.66, "2,042.66"),
            ),
        )
    }

    @Test
    fun `the answer about spending draws purchases, budgets and the biggest purchase`() {
        // By hand: 59 purchases by choice in October and 62 in November, the typical one 14.20 and
        // 16.50, each line over August to November. In November groceries came to 332.50 of 300.00,
        // and all spending to 2,042.66 of 1,800.00; groceries went over in 3 of the 4 finished
        // months.
        val panels = InsightsSample.SpendingAnswer.panels

        // then
        panels.drop(3) shouldBe listOf(
            SavedPanel(
                kind = "tiles",
                title = "Purchases by choice in November",
                finding = "The typical purchase rose from 14.20\u00A0EUR to 16.50\u00A0EUR",
                notes = emptyList(),
                items = listOf(
                    SavedItem("Purchases", count(62.0, "62"), "59 in October", trend = listOf(68.0, 58.0, 59.0, 62.0)),
                    SavedItem(
                        "Typical purchase",
                        eur(16.5, "16.50"),
                        "14.20\u00A0EUR in October",
                        trend = listOf(14.9, 13.75, 14.2, 16.5),
                    ),
                ),
            ),
            SavedPanel(
                kind = "budgets",
                title = "Budgets",
                finding = "Both budgets went over in November",
                notes = listOf("Groceries went over in 3 of the 4 finished months"),
                buckets = Months,
                highlight = 4,
                budgets = listOf(
                    SavedBudget("Groceries", spent = eur(332.5, "332.50"), limit = eur(300.0, "300.00")),
                    SavedBudget("All spending", spent = eur(2_042.66, "2,042.66"), limit = eur(1_800.0, "1,800.00")),
                ),
            ),
            SavedPanel(
                kind = "finding",
                title = "",
                finding = "The biggest purchase by choice was 289.00\u00A0EUR, on Nov 28",
                notes = listOf("In Shopping"),
            ),
        )
    }

    private companion object {
        // The sample's months: July cut short, as the period starts on Jul 10, and December running.
        val Months = listOf(
            SavedBucket("2026-07", "July", finished = true, whole = false),
            SavedBucket("2026-08", "August", finished = true, whole = true),
            SavedBucket("2026-09", "September", finished = true, whole = true),
            SavedBucket("2026-10", "October", finished = true, whole = true),
            SavedBucket("2026-11", "November", finished = true, whole = true),
            SavedBucket("2026-12", "December", finished = false, whole = false),
        )
    }
}
