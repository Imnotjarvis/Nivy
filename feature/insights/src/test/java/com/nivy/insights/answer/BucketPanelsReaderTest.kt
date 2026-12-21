package com.nivy.insights.answer

import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedBucket
import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedPanel
import com.nivy.data.insights.SavedSeries
import com.nivy.domain.usecase.insights.BudgetFigures
import com.nivy.domain.usecase.insights.CategorySpending
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.InsightsPeriod
import com.nivy.insights.InsightsSample
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.JsonObject
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/**
 * The kinds drawn over a period's buckets from the payload's own series, as they're kept, over
 * [InsightsSample]'s payload, each figure checked against one worked out by hand from the sample; and
 * what leaves one out, each time beside a panel that passes, which is kept.
 */
class BucketPanelsReaderTest {
    private val payload = InsightsSample.Payload

    @Before
    fun setUp() {
        // Amounts and shares as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    private fun read(vararg panels: JsonObject, over: InsightsPayload = payload): List<SavedPanel> =
        readPanels(answerWith(*panels), over, question = null, offered = ModelsKinds)

    // A panel of [kind] with words that pass, whatever it's of.
    private fun of(kind: String, series: List<String> = emptyList(), highlight: String = "", against: String = "") =
        panel(
            kind,
            title = "By month",
            finding = "Rent was the same each month",
            series = series,
            highlight = highlight,
            against = against,
        )

    @Test
    fun `paired bars are income and spending over the months, one of them picked out`() {
        read(
            panel(
                "pairedBars",
                title = "Income and expenses by month",
                finding = "{2026-09} left the most, {saved.2026-09}",
                notes = listOf("{saved.avg} a month on average"),
                highlight = "2026-09",
            ),
        ) shouldBe listOf(
            SavedPanel(
                kind = "pairedBars",
                title = "Income and expenses by month",
                finding = "September left the most, 997.43\u00A0EUR",
                notes = listOf("635.72\u00A0EUR a month on average"),
                buckets = Months,
                series = listOf(
                    amounts("income", 1_600.0, 2_400.0, 2_650.0, 2_400.0, 2_400.0, 2_400.0),
                    amounts("spending", 1_120.4, 1_882.32, 1_652.57, 1_729.56, 2_042.66, 1_493.16),
                ),
                highlight = 2,
            ),
        )
    }

    @Test
    fun `saved bars are what each month saved, against the average of the whole ones`() {
        // By hand: income less spending, a month at a time; over August to November, 517.68, 997.43,
        // 670.44 and 357.34, 635.72 a month on average.
        read(
            panel("savedBars", title = "Saved each month", finding = "You saved {saved.avg} a month on average"),
        ) shouldBe listOf(
            SavedPanel(
                kind = "savedBars",
                title = "Saved each month",
                finding = "You saved 635.72\u00A0EUR a month on average",
                notes = emptyList(),
                buckets = Months,
                series = listOf(amounts("saved", 479.6, 517.68, 997.43, 670.44, 357.34, 906.84)),
                against = eur(635.72, "635.72"),
            ),
        )
    }

    @Test
    fun `saved bars go below zero in a month that spent more than came in, which can be picked out`() {
        // given: November's income 2,000.00, less its 2,042.66 of spending, 42.66 below zero
        val lessIncome = payload.copy(income = listOf(1_600.0, 2_400.0, 2_650.0, 2_400.0, 2_000.0, 2_400.0))

        // when
        val panel = read(of("savedBars", highlight = "2026-11"), over = lessIncome).single()

        // then
        panel.series shouldBe listOf(amounts("saved", 479.6, 517.68, 997.43, 670.44, -42.66, 906.84))
        panel.highlight shouldBe 4
    }

    @Test
    fun `saved bars without a whole month have no average`() {
        // given: November from the 10th, and December to the 17th
        val cut = payloadOver(first = LocalDate.of(2026, 11, 10))

        // when
        val panel = read(of("savedBars"), over = cut).single()

        // then
        panel.against.shouldBeNull()
        panel.series shouldBe listOf(amounts("saved", 60.0, 60.0))
    }

    @Test
    fun `the share of income saved is of the whole months alone, without July cut short or December running`() {
        // By hand: 517.68 of 2,400.00 in August, 997.43 of 2,650.00 in September, 670.44 and 357.34 of
        // 2,400.00 in October and November. On average 2,462.50 came in and 1,826.78 went out a month,
        // which leaves 25.8%.
        read(
            panel(
                "rateLine",
                title = "Share of income saved",
                finding = "{savedShare.2026-09} of {2026-09}'s income was saved",
                highlight = "2026-09",
            ),
        ) shouldBe listOf(
            SavedPanel(
                kind = "rateLine",
                title = "Share of income saved",
                finding = "37.6% of September's income was saved",
                notes = emptyList(),
                buckets = Months.slice(1..4),
                series = listOf(
                    SavedSeries(
                        "savedShare",
                        SavedMeasure.Share,
                        listOf(517.68 / 2_400, 997.43 / 2_650, 670.44 / 2_400, 357.34 / 2_400),
                    ),
                ),
                // September, among the whole months.
                highlight = 1,
                against = share((2_462.5 - 1_826.78) / 2_462.5, "25.8%"),
            ),
        )
    }

    @Test
    fun `a share of income saved picks out only a whole month with one`() {
        // given: nothing came in in October
        val withoutOctober = payload.copy(income = listOf(1_600.0, 2_400.0, 2_650.0, 0.0, 2_400.0, 2_400.0))

        // then: not December, running, nor July, cut short
        read(of("rateLine", highlight = "2026-12"), of("rateLine", highlight = "2026-07"), Saved) shouldBe
            read(Saved)
        // nor October, without a share, which stays a gap in the line
        read(of("rateLine", highlight = "2026-10"), Saved, over = withoutOctober).map { it.kind } shouldBe
            listOf("savedBars")
        read(of("rateLine", highlight = "2026-11"), over = withoutOctober).single().run {
            series.single().values shouldBe listOf(517.68 / 2_400, 997.43 / 2_650, null, 357.34 / 2_400)
            highlight shouldBe 3
        }
    }

    @Test
    fun `a share of income saved takes 3 whole months with one`() {
        val three = payload.copy(income = listOf(1_600.0, 2_400.0, 2_650.0, 0.0, 2_400.0, 2_400.0))
        val two = payload.copy(income = listOf(1_600.0, 2_400.0, 2_650.0, 0.0, 0.0, 2_400.0))
        read(of("rateLine"), over = three).size shouldBe 1
        read(of("rateLine"), over = two) shouldBe emptyList()
    }

    @Test
    fun `stacked bars of fixed and chosen spending keep them in that order, whichever way they come`() {
        // given
        val fixed = amounts("fixed", 750.0, 810.0, 810.0, 810.0, 810.0, 810.0)
        val chosen = amounts("chosen", 370.4, 1_072.32, 842.57, 919.56, 1_232.66, 573.16)

        // when
        val panels = read(
            of("stackedBars", series = listOf("fixed", "chosen"), highlight = "2026-11"),
            of("stackedBars", series = listOf("chosen", "fixed")),
        )

        // then
        panels.map { it.series } shouldBe listOf(listOf(fixed, chosen), listOf(fixed, chosen))
        panels.map { it.highlight } shouldBe listOf(4, null)
        panels.map { it.buckets } shouldBe listOf(Months, Months)
    }

    @Test
    fun `stacked bars of categories keep them in the model's order, each in its color`() {
        read(
            panel(
                "stackedBars",
                title = "By category",
                finding = "Shopping was highest in {2026-11}, {c.3.2026-11}",
                series = listOf("c.3", "c.1", " c.2 "),
                highlight = "2026-11",
            ),
        ) shouldBe listOf(
            SavedPanel(
                kind = "stackedBars",
                title = "By category",
                finding = "Shopping was highest in November, 425.00\u00A0EUR",
                notes = emptyList(),
                buckets = Months,
                series = listOf(
                    amounts("Shopping", 60.0, 230.0, 145.75, 281.0, 425.0, 120.0).copy(color = 0xFFE67B45.toInt()),
                    amounts("Rent", 750.0, 750.0, 750.0, 750.0, 750.0, 750.0).copy(color = 0xFF227373.toInt()),
                    amounts("Groceries", 210.5, 321.4, 298.1, 334.2, 332.5, 190.0).copy(color = 0xFF45E67B.toInt()),
                ),
                highlight = 4,
            ),
        )
    }

    @Test
    fun `stacked bars are of 2 to 6 categories, each once, and never of a mix`() {
        // given: 7 categories
        val seven = payload.copy(
            categories = List(7) { CategorySpending("c.${it + 1}", "Category ${it + 1}", List(6) { 10.0 }) },
        )
        val ids = { count: Int -> List(count) { "c.${it + 1}" } }

        // then
        read(of("stackedBars", series = ids(2)), over = seven).single().series.size shouldBe 2
        read(of("stackedBars", series = ids(6)), over = seven).single().series.size shouldBe 6
        listOf(
            emptyList(),
            ids(1),
            ids(7),
            listOf("c.1", "c.2", "c.1"),
            listOf("fixed"),
            listOf("fixed", "fixed"),
            listOf("fixed", "chosen", "c.1"),
            listOf("fixed", "c.1"),
            listOf("spending", "income"),
            listOf("budget.1", "c.1"),
            listOf("c.1", "c.99"),
        ).forEach { series ->
            read(of("stackedBars", series = series), Saved, over = seven).map { it.kind } shouldBe listOf("savedBars")
        }
    }

    @Test
    fun `stacked bars of nothing spent are left out`() {
        // given: 2 categories nothing was spent on in the period, beside one something was
        val nothing = List(6) { 0.0 }
        val unspent = payload.copy(
            categories = payload.categories.map { if (it.id == "c.1") it else it.copy(values = nothing) },
        )

        // then
        read(of("stackedBars", series = listOf("c.2", "c.3")), Saved, over = unspent).map { it.kind } shouldBe
            listOf("savedBars")
        read(of("stackedBars", series = listOf("c.1", "c.3")), over = unspent).size shouldBe 1
    }

    @Test
    fun `a budget month by month is what it spent in each, then what it allows in each`() {
        // By hand: 300.00 a month, for July's 22 days in the period, from the 10th, of its 31, 212.90;
        // all of it for December, still running.
        read(
            panel(
                "budgetTrack",
                title = "Groceries against their budget",
                finding = "Over {budget.1.amount} in {budget.1.overMonths} of the {budgets.months} finished months",
                notes = listOf("{budget.1.2026-10} in {2026-10}, the most"),
                series = listOf("budget.1"),
            ),
        ) shouldBe listOf(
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
        )
    }

    @Test
    fun `a month still running is allowed its whole budget, and one cut short its share, wherever the period ends`() {
        val track = of("budgetTrack", series = listOf("budget.1"))

        // given: on Dec 17, a period to December's end, then to its 10th
        listOf(LocalDate.of(2026, 12, 31), LocalDate.of(2026, 12, 10)).forEach { last ->
            val payload = payloadOver(first = LocalDate.of(2026, 10, 1), last = last)

            // then
            read(track, over = payload).single().series[1].values shouldBe listOf(300.0, 300.0, 300.0)
        }
        // given: a period to Nov 10, 10 of its 30 days, a month now gone by
        val cut = payloadOver(first = LocalDate.of(2026, 10, 1), last = LocalDate.of(2026, 11, 10))

        // then
        read(track, over = cut).single().series[1].values shouldBe listOf(300.0, 100.0)
    }

    @Test
    fun `a budget is allowed its share of months that start on the 25th`() {
        // given: from Oct 10 to Dec 17: 15 days of the 30 from Sep 25 to Oct 24, the 31 from Oct 25 to
        // Nov 24, and those from Nov 25 to Dec 24, still running
        val months = payloadOver(first = LocalDate.of(2026, 10, 10), startDay = 25)

        // when
        val panel = read(of("budgetTrack", series = listOf("budget.1")), over = months).single()

        // then
        panel.buckets.map { it.key } shouldBe listOf("2026-09", "2026-10", "2026-11")
        panel.series.map { it.values } shouldBe listOf(listOf(40.0, 40.0, 40.0), listOf(150.0, 300.0, 300.0))
    }

    @Test
    fun `a budget month by month is one budget, over months`() {
        listOf(
            emptyList(),
            listOf("budget.1", "budget.2"),
            listOf("budget.9"),
            listOf("c.2"),
            listOf("spending"),
        ).forEach { series ->
            read(of("budgetTrack", series = series), Saved).map { it.kind } shouldBe listOf("savedBars")
        }
        read(of("budgetTrack", series = listOf("budget.1")), over = byDay(5)) shouldBe emptyList()
        read(of("budgetTrack", series = listOf("budget.1")), over = byYear(3)) shouldBe emptyList()
        read(of("budgetTrack", series = listOf(" budget.2 "))).single().series.map { it.name } shouldBe
            listOf("All spending", "All spending")
    }

    @Test
    fun `income and spending added up run on to the last month so far, each a total of those before it`() {
        // By hand: 1,600.00, and 2,400.00 more, 4,000.00, then 6,650.00; 1,120.40, and 1,882.32 more,
        // 3,002.72, then 4,655.29; to 13,850.00 in and 9,920.67 out, the period's totals.
        read(
            panel("addedUp", title = "Added up since {2026-07}", finding = "{saved.total} more in than out so far"),
        ) shouldBe listOf(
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
    fun `income and spending added up go on over the days still to come, without a value`() {
        // given: the 2 days gone by of a week to Dec 22, on its second day
        val week = payloadOver(
            first = LocalDate.of(2026, 12, 16),
            last = LocalDate.of(2026, 12, 22),
            grouping = InsightsGrouping.Day,
        )

        // when
        val panel = read(of("addedUp"), over = week).single()

        // then
        panel.buckets shouldBe listOf(
            SavedBucket("2026-12-16", "Dec 16", finished = true, whole = true),
            SavedBucket("2026-12-17", "Dec 17", finished = false, whole = true),
            SavedBucket("2026-12-18", "", finished = false, whole = true),
            SavedBucket("2026-12-19", "", finished = false, whole = true),
            SavedBucket("2026-12-20", "", finished = false, whole = true),
            SavedBucket("2026-12-21", "", finished = false, whole = true),
            SavedBucket("2026-12-22", "", finished = false, whole = true),
        )
        panel.series shouldBe listOf(
            amounts("income", 100.0, 200.0, null, null, null, null, null),
            amounts("spending", 40.0, 80.0, null, null, null, null, null),
        )
    }

    @Test
    fun `the months to come start on the person's day, and the one running isn't among them`() {
        // given: on Dec 17, to Feb 10: the month from Nov 25 is running, and those from Dec 25 and Jan 25
        // are still to come
        val onThe25th = payloadOver(
            first = LocalDate.of(2026, 9, 25),
            last = LocalDate.of(2027, 2, 10),
            startDay = 25,
        )
        val toItsEnd = payload.copy(period = InsightsPeriod(LocalDate.of(2026, 7, 10), LocalDate.of(2026, 12, 31)))

        // then
        read(of("addedUp"), over = onThe25th).single().run {
            buckets.map { it.key } shouldBe listOf("2026-09", "2026-10", "2026-11", "2026-12", "2027-01")
            buckets.map { it.name.isEmpty() } shouldBe listOf(false, false, false, true, true)
            series[0].values shouldBe listOf(100.0, 200.0, 300.0, null, null)
        }
        // and with months from the 1st, December goes on to its end, with none to come after it
        read(of("addedUp"), over = toItsEnd).single().buckets shouldBe Months
    }

    @Test
    fun `the years to come go on after this one`() {
        val years = payloadOver(
            first = LocalDate.of(2025, 1, 1),
            last = LocalDate.of(2028, 6, 30),
            grouping = InsightsGrouping.Year,
        )
        read(of("addedUp"), over = years).single().run {
            buckets.map { it.key } shouldBe listOf("2025", "2026", "2027", "2028")
            series[1].values shouldBe listOf(40.0, 80.0, null, null)
        }
    }

    @Test
    fun `amounts added up stay to the cent`() {
        // given: 0.10 spent a day, which adds up to 0.30000000000000004 as it's counted in binary
        val dimes = byDay(3).copy(spending = listOf(0.1, 0.1, 0.1))

        // then
        read(of("addedUp"), over = dimes).single().series[1].values shouldBe listOf(0.1, 0.2, 0.3)
    }

    @Test
    fun `only a bucket of the period's can be picked out`() {
        listOf(
            of("pairedBars", highlight = "2026-06"),
            of("savedBars", highlight = "November"),
            of("rateLine", highlight = "{2026-11}"),
            of("stackedBars", series = listOf("fixed", "chosen"), highlight = "2026-13"),
        ).forEach { panel -> read(panel, Saved) shouldBe read(Saved) }
    }

    @Test
    fun `a slot its kind doesn't use leaves its panel out`() {
        val track = listOf("budget.1")
        listOf(
            of("pairedBars", series = listOf("income", "spending")),
            of("savedBars", series = listOf("saved")),
            of("savedBars", against = "{saved.avg}"),
            of("rateLine", series = listOf("savedShare")),
            of("stackedBars", series = listOf("fixed", "chosen"), against = "{spending.total}"),
            of("budgetTrack", series = track, highlight = "2026-11"),
            of("addedUp", series = listOf("income", "spending")),
            of("addedUp", highlight = "2026-11"),
        ).forEach { panel -> read(panel, Saved) shouldBe read(Saved) }
    }

    @Test
    fun `a panel over the buckets needs a title and a finding, as bars do`() {
        ModelsKinds.filter { it >= PanelKind.PairedBars }.forEach { kind ->
            val series = when (kind) {
                PanelKind.StackedBars -> listOf("fixed", "chosen")
                PanelKind.BudgetTrack -> listOf("budget.1")
                else -> emptyList()
            }
            val finding = "Rent was the same each month"
            read(panel(kind.key, title = "By month", finding = finding, series = series)).size shouldBe 1
            read(panel(kind.key, finding = finding, series = series), Saved) shouldBe read(Saved)
            read(panel(kind.key, title = "By month", series = series), Saved) shouldBe read(Saved)
            read(panel(kind.key, title = "Top 3", finding = finding, series = series), Saved) shouldBe read(Saved)
        }
    }

    @Test
    fun `income, what's saved and its share aren't drawn over days`() {
        read(of("pairedBars"), of("savedBars"), of("rateLine"), Spending, over = byDay(5)).map { it.kind } shouldBe
            listOf("bars")
    }

    @Test
    fun `over more than 37 days, only the lines added up are drawn`() {
        val over38 = byDay(38)
        val stacked = of("stackedBars", series = listOf("fixed", "chosen"))
        read(stacked, of("addedUp"), over = over38).map { it.kind } shouldBe listOf("addedUp")
        read(stacked, over = byDay(37)).single().buckets.size shouldBe 37
    }

    @Test
    fun `a budget named twice in the payload is kept by its own figures`() {
        // given: 2 budgets of the same name, as two of the same categories have
        val twins = payload.copy(
            budgets = payload.budgets?.copy(
                items = listOf(twin("budget.1", amount = 300.0, spent = 40.0), twin("budget.2", 100.0, spent = 90.0)),
            ),
        )

        // when
        val panel = read(of("budgetTrack", series = listOf("budget.2")), over = twins).single()

        // then: 100.00 a month, December's included, and 70.97 of it for July's 22 days of 31
        panel.series shouldBe listOf(
            amounts("Groceries", 90.0, 90.0, 90.0, 90.0, 90.0, 90.0),
            amounts("Groceries", 70.97, 100.0, 100.0, 100.0, 100.0, 100.0),
        )
    }

    private fun twin(id: String, amount: Double, spent: Double) = BudgetFigures(
        id = id,
        name = "Groceries",
        amount = amount,
        limit = amount,
        spent = spent * 6,
        overMonths = 0,
        byBucket = List(6) { spent },
    )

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

        // Panels that pass, beside those that don't.
        val Saved = panel("savedBars", title = "Saved each month", finding = "You saved the least in {2026-11}")
        val Spending = panel(
            "bars",
            title = "Each day",
            finding = "Spending was the same each day",
            series = listOf("spending"),
        )

        fun amounts(name: String, vararg values: Double?) =
            SavedSeries(name, SavedMeasure.Amount, values.toList())
    }
}
