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
import com.nivy.insights.YearSample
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
                title = "",
                finding = "",
                notes = emptyList(),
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

    @Test
    fun `the answer about the months states what was saved and spent over them`() {
        // By hand: 1,600.00 in July, 2,650.00 in September and 2,400.00 in each of the other 4 months
        // come to 13,850.00, and spending to 9,920.67, which leaves 3,929.33, 28.4% of it; and spending
        // over August to November is 1,826.78 a month.
        val answer = InsightsSample.MonthsAnswer

        // then
        answer.facts shouldBe listOf(
            SavedFact(
                "You saved 28.4% of your income since July",
                listOf("13,850.00\u00A0EUR came in and 9,920.67\u00A0EUR was spent"),
            ),
            SavedFact("Spending came to 1,826.78\u00A0EUR a month", listOf("Over the 4 finished months")),
        )
        answer.currency shouldBe "EUR"
    }

    @Test
    fun `the answer about the months draws what came in, what was spent and what was saved`() {
        // By hand: 2,650.00 less 1,652.57 in September, 997.43, 37.6% of it, the most; 2,400.00 less
        // 2,042.66 in November, 357.34, 14.9% of it, the least. Over August to November 635.72 was
        // saved a month, 25.8% of 2,462.50.
        val panels = InsightsSample.MonthsAnswer.panels

        // then
        panels.take(3) shouldBe listOf(
            SavedPanel(
                kind = "pairedBars",
                title = "Income and expenses by month",
                finding = "September left the most, 997.43\u00A0EUR",
                notes = listOf("2,650.00\u00A0EUR in, 1,652.57\u00A0EUR out"),
                buckets = Months,
                series = listOf(
                    amounts("income", 1_600.0, 2_400.0, 2_650.0, 2_400.0, 2_400.0, 2_400.0),
                    amounts("spending", 1_120.4, 1_882.32, 1_652.57, 1_729.56, 2_042.66, 1_493.16),
                ),
                highlight = 2,
            ),
            SavedPanel(
                kind = "savedBars",
                title = "Saved each month",
                finding = "November saved the least, 357.34\u00A0EUR",
                notes = listOf("14.9% of its income"),
                buckets = Months,
                series = listOf(amounts("saved", 479.6, 517.68, 997.43, 670.44, 357.34, 906.84)),
                highlight = 4,
                against = eur(635.72, "635.72"),
            ),
            SavedPanel(
                kind = "rateLine",
                title = "Share of income saved",
                finding = "37.6% of September's income was saved",
                notes = emptyList(),
                // August to November, the whole months.
                buckets = Months.slice(1..4),
                series = listOf(
                    SavedSeries(
                        "savedShare",
                        SavedMeasure.Share,
                        listOf(517.68 / 2_400, 997.43 / 2_650, 670.44 / 2_400, 357.34 / 2_400),
                    ),
                ),
                highlight = 1,
                against = share((2_462.5 - 1_826.78) / 2_462.5, "25.8%"),
            ),
        )
    }

    @Test
    fun `the answer about the months draws spending in parts, against a budget and added up`() {
        // By hand: flexible spending was highest in November, 1,232.66. Groceries went over 300.00 in
        // August, October and November, the most in October, 334.20; July's 22 days in the period allow
        // 212.90 of it, and December, still running, all of it. By December 13,850.00 had come in and
        // 9,920.67 gone out, 3,929.33 less.
        val panels = InsightsSample.MonthsAnswer.panels

        // then
        panels.drop(3) shouldBe listOf(
            SavedPanel(
                kind = "stackedBars",
                title = "Fixed and flexible",
                finding = "Flexible spending was highest in November, 1,232.66\u00A0EUR",
                notes = emptyList(),
                buckets = Months,
                series = listOf(
                    amounts("fixed", 750.0, 810.0, 810.0, 810.0, 810.0, 810.0),
                    amounts("chosen", 370.4, 1_072.32, 842.57, 919.56, 1_232.66, 573.16),
                ),
                highlight = 4,
            ),
            SavedPanel(
                kind = "budgetTrack",
                title = "Groceries against their budget",
                finding = "Over 300.00\u00A0EUR in 3 of the 4 finished months",
                notes = listOf("334.20\u00A0EUR in October, the most"),
                buckets = Months,
                series = listOf(
                    amounts("Groceries", 210.5, 321.4, 298.1, 334.2, 332.5, 190.0),
                    amounts("Groceries", 212.9, 300.0, 300.0, 300.0, 300.0, 300.0),
                ),
            ),
            SavedPanel(
                kind = "addedUp",
                title = "Added up since July",
                finding = "3,929.33\u00A0EUR more in than out so far",
                notes = emptyList(),
                buckets = Months,
                series = listOf(
                    amounts("income", 1_600.0, 4_000.0, 6_650.0, 9_050.0, 11_450.0, 13_850.0),
                    amounts("spending", 1_120.4, 3_002.72, 4_655.29, 6_384.85, 8_427.51, 9_920.67),
                ),
            ),
        )
    }

    @Test
    fun `the panels over 13 months say what their payload works out to`() {
        // By hand, over January to November: 20,527.79 was spent, 1,866.16 a month. In March 2,756.98
        // was spent, 1,956.98 of it by choice, and 2,400.00 came in, 356.98 less, 14.9% of it. September
        // left 2,650.00 less 1,652.57. Groceries went over 300.00 in 7 of the 11 months, the most in
        // October, 334.20. By Dec 17, 2,400.00 had come in and 1,493.16 gone out in December, 906.84
        // less.
        YearSample.Panels.map { it.finding to it.notes } shouldBe listOf(
            "Spending was highest in March, 2,756.98\u00A0EUR" to
                listOf("1,866.16\u00A0EUR a month on average over the 11 finished months"),
            "September left the most, 997.43\u00A0EUR" to listOf("2,650.00\u00A0EUR in, 1,652.57\u00A0EUR out"),
            "March is the only month that spent more than came in" to listOf("356.98\u00A0EUR more"),
            "Only March is below zero, at -14.9% of its income" to emptyList(),
            "Flexible spending was highest in March, 1,956.98\u00A0EUR" to emptyList(),
            "Over 300.00\u00A0EUR in 7 of the 11 finished months" to listOf("334.20\u00A0EUR in October, the most"),
            "Shopping was highest in November, 425.00\u00A0EUR" to emptyList(),
            "906.84\u00A0EUR more in than out so far" to emptyList(),
        )
    }

    @Test
    fun `over 13 months, each chart has last December cut, and this one running, but the share of income saved`() {
        // given
        val panels = YearSample.Panels.take(6)
        val saved = panels[2]
        val rate = panels[3]
        val track = panels[5]

        // then
        (panels - rate).forEach { panel ->
            panel.buckets.map { it.whole } shouldBe listOf(false) + List(11) { true } + false
            panel.buckets.map { it.finished } shouldBe List(12) { true } + false
        }
        // and what was saved in each, March's 356.98 below zero, picked out as the fourth, and on
        // average over the whole months: 27,150.00 came in, 2,468.18 a month, less 1,866.16
        saved.highlight shouldBe 3
        saved.against shouldBe eur(602.02, "602.02")
        saved.series.single().values shouldBe listOf(
            609.75, 707.6, 854.4, -356.98, 681.65, 587.2, 885.9, 719.55, 517.68, 997.43, 670.44, 357.34, 906.84,
        )
        // and the share of it over January to November alone, March the third
        rate.buckets.map { it.name } shouldBe listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November",
        )
        rate.highlight shouldBe 2
        rate.against shouldBe share((2_468.18 - 1_866.16) / 2_468.18, "24.4%")
        rate.series.single().values[2] shouldBe -356.98 / 2_400
        // and Groceries' 300.00 a month, for 15 days of last December's 31, and all of this one
        track.series[1].values shouldBe listOf(145.16) + List(12) { 300.0 }
    }

    @Test
    fun `December added up day by day runs to its end`() {
        // By hand: 810.00 on the 1st, 12.50 more on the 2nd, 822.50, and so on to 1,493.16 on the 17th;
        // 2,400.00 on the 4th. The 14 days from the 18th on are still to come.
        val added = YearSample.Panels.last()
        val (income, spending) = added.series.map { it.values }

        // then
        added.buckets.map { it.key } shouldBe List(31) { "2026-12-%02d".format(it + 1) }
        income shouldBe List(3) { 0.0 } + List(14) { 2_400.0 } + List(14) { null }
        spending shouldBe listOf(
            810.0, 822.5, 865.7, 865.7, 927.05, 955.95, 955.95, 971.7, 1_068.1,
            1_101.2, 1_101.2, 1_149.0, 1_259.0, 1_281.4, 1_371.3, 1_402.56, 1_493.16,
        ) + List(14) { null }
    }

    private fun amounts(name: String, vararg values: Double) =
        SavedSeries(name, SavedMeasure.Amount, values.toList())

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
