package com.nivy.insights.answer

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.data.insights.SavedAnswer
import com.nivy.data.insights.SavedBudget
import com.nivy.data.insights.SavedItem
import com.nivy.data.insights.SavedOver
import com.nivy.data.insights.SavedPanel
import com.nivy.data.insights.SavedSplit
import com.nivy.data.insights.SavedSplitParts
import com.nivy.domain.usecase.insights.CategorySpending
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.insights.InsightsSample
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.YearMonth
import java.util.Locale

/**
 * The panels the reader keeps, over [InsightsSample]'s payload: each figure checked against one
 * worked out by hand from the sample.
 */
class PanelReaderTest {
    private val payload = InsightsSample.Payload

    // Saved answers as the settings keep them.
    private val format = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        // Amounts and shares as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    private fun read(
        vararg panels: JsonObject,
        question: String? = null,
        payload: InsightsPayload = this.payload,
    ): List<SavedPanel> = readPanels(answerWith(*panels), payload, question, ModelsKinds)

    @Test
    fun `a finding is its words alone, and may go without a title`() {
        read(
            panel(
                "finding",
                finding = "Spending was highest in {2026-11}, at {spending.2026-11}",
                notes = listOf("{spending.avg} a month on average"),
            ),
        ) shouldBe listOf(
            SavedPanel(
                kind = "finding",
                title = "",
                finding = "Spending was highest in November, at 2,042.66\u00A0EUR",
                notes = listOf("1,826.78\u00A0EUR a month on average"),
            ),
        )
    }

    @Test
    fun `a panel's words have the question's numbers in the format chosen, as a sentence does`() {
        // given
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA

        // when
        val panel = read(
            panel(
                "rows",
                title = "Saving 5,000",
                finding = "It's 5,000 at {saved.avg} a month",
                notes = listOf("Of 5,000"),
                items = listOf(item("Months to 5,000", "{calcCount:5000/saved.avg}", "For 5,000")),
            ),
            question = "How long until I've saved 5000 EUR?",
        ).single()

        // then
        panel shouldBe SavedPanel(
            kind = "rows",
            title = "Saving 5.000",
            finding = "It's 5.000 at 635,72\u00A0EUR a month",
            notes = listOf("Of 5.000"),
            // By hand from the sample: 5,000 over the 635.72 saved a month.
            items = listOf(SavedItem("Months to 5.000", panel.items.single().value, "For 5.000")),
        )
        panel.items.single().value.written shouldBe "7,9"
    }

    @Test
    fun `tiles are figures, a plain id's with the trend of its series, a formula's without one`() {
        read(
            panel(
                "tiles",
                title = "Over the period",
                finding = "You spent {spending.avg} a month on average",
                items = listOf(
                    item("Spending", "{spending.avg}", "A month on average"),
                    item("Groceries", "{c.2.total}"),
                    item("Purchases", "{habits.purchases}", "By choice"),
                    item("Set aside", "{calc:split.salary*0.4}", "At 40%"),
                ),
            ),
            question = InsightsSample.Question,
        ) shouldBe listOf(
            SavedPanel(
                kind = "tiles",
                title = "Over the period",
                finding = "You spent 1,826.78\u00A0EUR a month on average",
                notes = emptyList(),
                items = listOf(
                    // Each line over the months the averages count, August to November.
                    SavedItem(
                        "Spending",
                        eur(1_826.78, "1,826.78"),
                        "A month on average",
                        trend = listOf(1_882.32, 1_652.57, 1_729.56, 2_042.66),
                    ),
                    SavedItem("Groceries", eur(1_686.7, "1,686.70"), "", trend = listOf(321.4, 298.1, 334.2, 332.5)),
                    // No series is under habits, nor under a formula.
                    SavedItem("Purchases", count(301.0, "301"), "By choice"),
                    SavedItem("Set aside", eur(960.0, "960.00"), "At 40%"),
                ),
            ),
        )
    }

    @Test
    fun `a tile's trend is the series its id is under, the id less its last part`() {
        // when
        val tiles = read(
            panel(
                "tiles",
                title = "November",
                finding = "Spending came to {spending.2026-11}",
                items = listOf(
                    item("Spending", "{spending.2026-11}"),
                    item("Groceries budget", "{budget.1.spent}"),
                    item("Purchases", "{purchases.2026-11}"),
                    item("Set aside", "{split.setAsideShare}"),
                ),
            ),
        ).single()

        // then: each over August to November
        tiles.items.map { it.value to it.trend } shouldBe listOf(
            eur(2_042.66, "2,042.66") to listOf(1_882.32, 1_652.57, 1_729.56, 2_042.66),
            eur(1_686.7, "1,686.70") to listOf(321.4, 298.1, 334.2, 332.5),
            count(62.0, "62") to listOf(68.0, 58.0, 59.0, 62.0),
            share(0.1, "10.0%") to null,
        )
    }

    @Test
    fun `a tile's line is only of the months the averages count, never July cut short or December running`() {
        // when
        val tile = read(
            panel(
                "tiles",
                title = "Shopping",
                finding = "Shopping came to {c.3.2026-12} in {2026-12} so far",
                items = listOf(item("Shopping", "{c.3.2026-12}")),
            ),
        ).single().items.single()

        // then: August to November, without July's 60.00 or December's 120.00
        tile.trend shouldBe listOf(230.0, 145.75, 281.0, 425.0)
    }

    @Test
    fun `a tile has no line over fewer than 3 whole months, or with a month among them without a value`() {
        // given: August and September cut short, as from a period starting on Sep 10; and no
        // purchase by choice in September, so no typical one
        val cut = payload.copy(
            buckets = payload.buckets.map { if (it.key <= "2026-09") it.copy(whole = false) else it },
        )
        val noneInSeptember = payload.copy(
            bucketHabits = payload.bucketHabits.copy(typical = listOf(12.8, 14.9, null, 14.2, 16.5, 14.1)),
        )
        val tiles = panel(
            "tiles",
            title = "November",
            finding = "Spending came to {spending.2026-11}",
            items = listOf(item("Spending", "{spending.2026-11}"), item("Typical purchase", "{typical.2026-11}")),
        )

        // when
        val overTwo = readPanels(answerWith(tiles), cut, null, ModelsKinds).single()
        val withNone = readPanels(answerWith(tiles), noneInSeptember, null, ModelsKinds).single()

        // then
        overTwo.items.map { it.trend } shouldBe listOf(null, null)
        withNone.items.map { it.trend } shouldBe listOf(listOf(1_882.32, 1_652.57, 1_729.56, 2_042.66), null)
    }

    @Test
    fun `bars over a series keep the buckets, the series by its name, and the bucket picked out`() {
        read(
            panel(
                "bars",
                title = "Shopping by month",
                finding = "Shopping was highest in {2026-11}, at {c.3.2026-11}",
                series = listOf("c.3"),
                highlight = "2026-11",
            ),
        ) shouldBe listOf(
            SavedPanel(
                kind = "bars",
                title = "Shopping by month",
                finding = "Shopping was highest in November, at 425.00\u00A0EUR",
                notes = emptyList(),
                buckets = SampleMonths,
                series = listOf(
                    amounts("Shopping", 60.0, 230.0, 145.75, 281.0, 425.0, 120.0),
                ),
                highlight = 4,
            ),
        )
    }

    @Test
    fun `buckets keep July cut short and December still running, as bars and budgets draw them`() {
        // when
        val buckets = read(
            panel("bars", title = "Spending by month", finding = "It rose in {2026-11}", series = listOf("spending")),
        ).single().buckets

        // then
        buckets.map { Triple(it.name, it.finished, it.whole) } shouldBe listOf(
            Triple("July", true, false),
            Triple("August", true, true),
            Triple("September", true, true),
            Triple("October", true, true),
            Triple("November", true, true),
            Triple("December", false, false),
        )
    }

    @Test
    fun `bars never go below zero, so a panel with a value below it, a series' or a figure's, is left out`() {
        // given: November's income 2,000.00, less its 2,042.66 of spending, 42.66 below zero
        val lessIncome = payload.copy(income = listOf(1_600.0, 2_400.0, 2_650.0, 2_400.0, 2_000.0, 2_400.0))
        val saved = panel("bars", title = "Saved", finding = "You saved least in {2026-11}", series = listOf("saved"))
        // Groceries less shopping: 332.50 less 425.00 in November, 92.50 below zero
        val figures = panel(
            "bars",
            title = "Groceries against shopping",
            finding = "Shopping came to more than groceries in {2026-11}",
            items = listOf(
                item("October", "{calc:c.2.2026-10-c.3.2026-10}"),
                item("November", "{calc:c.2.2026-11-c.3.2026-11}"),
            ),
        )

        // when
        val panels = readPanels(answerWith(saved, figures), lessIncome, null, ModelsKinds)

        // then
        panels shouldBe emptyList()
        // and the same bars are kept where every month saved something
        read(saved).single().series.single().values shouldBe listOf(479.6, 517.68, 997.43, 670.44, 357.34, 906.84)
    }

    @Test
    fun `bars of a series with fewer than 2 values are left out, as a bar of nothing reads as a low month`() {
        // given: a typical purchase only in November, then in October and November too
        val one = payload.copy(
            bucketHabits = payload.bucketHabits.copy(typical = listOf(null, null, null, null, 16.5, null)),
        )
        val two = payload.copy(
            bucketHabits = payload.bucketHabits.copy(typical = listOf(null, null, null, 14.2, 16.5, null)),
        )
        val bars = panel(
            "bars",
            title = "Typical purchase",
            finding = "It was {typical.2026-11} in {2026-11}",
            series = listOf("typical"),
        )

        // then
        readPanels(answerWith(bars), one, null, ModelsKinds) shouldBe emptyList()
        readPanels(answerWith(bars), two, null, ModelsKinds).single().series.single().values shouldBe
            listOf(null, null, null, 14.2, 16.5, null)
    }

    @Test
    fun `bars of figures pick one out by its value as written`() {
        read(
            panel(
                "bars",
                title = "November by category",
                finding = "Rent was the most in {2026-11}",
                items = listOf(
                    item("Rent", "{c.1.2026-11}"),
                    item("Groceries", "{c.2.2026-11}"),
                    item("Shopping", "{c.3.2026-11}"),
                ),
                highlight = " {c.3.2026-11} ",
            ),
        ) shouldBe listOf(
            SavedPanel(
                kind = "bars",
                title = "November by category",
                finding = "Rent was the most in November",
                notes = emptyList(),
                items = listOf(
                    SavedItem("Rent", eur(750.0, "750.00"), ""),
                    SavedItem("Groceries", eur(332.5, "332.50"), ""),
                    SavedItem("Shopping", eur(425.0, "425.00"), ""),
                ),
                highlight = 2,
            ),
        )
    }

    @Test
    fun `shares are amounts of a whole, one picked out`() {
        // By hand: 4,500.00 of rent over 9,920.67 of spending is 45.4%.
        read(
            panel(
                "shares",
                title = "Where spending went",
                finding = "Rent was {calcPct:c.1.total/spending.total} of spending",
                items = listOf(
                    item("Rent", "{c.1.total}"),
                    item("Groceries", "{c.2.total}"),
                    item("Shopping", "{c.3.total}"),
                ),
                against = "{spending.total}",
                highlight = "{c.2.total}",
            ),
        ) shouldBe listOf(
            SavedPanel(
                kind = "shares",
                title = "Where spending went",
                finding = "Rent was 45.4% of spending",
                notes = emptyList(),
                items = listOf(
                    SavedItem("Rent", eur(4_500.0, "4,500.00"), ""),
                    SavedItem("Groceries", eur(1_686.7, "1,686.70"), ""),
                    SavedItem("Shopping", eur(1_261.75, "1,261.75"), ""),
                ),
                highlight = 1,
                against = eur(9_920.67, "9,920.67"),
            ),
        )
    }

    @Test
    fun `rows are named figures of any measure, each with its note`() {
        read(
            panel(
                "rows",
                title = "Your habits",
                finding = "{habits.busiestWeekday} was the busiest day",
                items = listOf(
                    item("Typical purchase", "{habits.typicalPurchase}", "The median"),
                    item("Weekends", "{habits.weekendShare}", "Of spending by choice"),
                    item("No-spend days", "{habits.noSpendDays}", "Of {habits.trackedDays} days"),
                ),
            ),
        ) shouldBe listOf(
            SavedPanel(
                kind = "rows",
                title = "Your habits",
                finding = "Saturday was the busiest day",
                notes = emptyList(),
                items = listOf(
                    SavedItem("Typical purchase", eur(14.5, "14.50"), "The median"),
                    SavedItem("Weekends", share(0.4123, "41.2%"), "Of spending by choice"),
                    SavedItem("No-spend days", count(23.0, "23"), "Of 161 days"),
                ),
            ),
        )
    }

    @Test
    fun `the split is the payload's now, and with the share the question asked about set aside`() {
        // By hand: 40% of 2,400.00 is 960.00, which leaves 2,400.00 less 900.00 of bills, 100.00 of
        // investments and the 960.00, 440.00, and that less the 573.16 spent, 133.16 below zero.
        read(
            panel(
                "split",
                title = "Your salary split",
                finding = "Setting aside 40% is {calc:split.salary*0.4} a month",
                notes = listOf("{split.spent} already spent this month"),
                rate = 0.4,
            ),
            question = InsightsSample.Question,
        ) shouldBe listOf(
            SavedPanel(
                kind = "split",
                // With a share asked, every word on the panel is Nivy's.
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
        )
    }

    @Test
    fun `the split keeps what earlier months went over, taken from what's left now and at the share asked`() {
        // given: November 100.00 over, so 486.84 left
        val payload = InsightsSample.Payload.copy(split = InsightsSample.SplitAfterOver)

        // when
        val panel = read(panel("split", rate = 0.4), question = InsightsSample.Question, payload = payload).single()

        // then: by hand, the 440.00 that 40% leaves, less the 573.16 spent and those 100.00
        val split = checkNotNull(panel.split)
        split.now.left shouldBe eur(486.84, "486.84")
        split.asked?.left shouldBe eur(-233.16, "-233.16")
        val november = YearMonth.of(2026, 11)
        listOf(split.now.over, split.asked?.over) shouldBe
            List(2) { SavedOver(eur(100.0, "100.00"), first = november, last = november) }
    }

    @Test
    fun `a split with a rate keeps none of the model's words, even those that wouldn't pass`() {
        // given: a title, a finding with a share the question doesn't hold, so a placeholder that
        // can't be worked out, and notes, as a model that still writes them would
        val split = panel(
            "split",
            title = "Salary split with 40% set aside",
            finding = "Setting aside 40% leaves {calc:split.salary-split.bills-split.investments-split.salary*0.5}",
            notes = listOf("{split.spent} already spent by choice this month", "{nothing.here}"),
            rate = 0.4,
        )

        // when
        val kept = read(split, question = InsightsSample.Question).single()

        // then: kept, with its words Nivy's to write, and the split with 40% set aside as ever
        listOf(kept.title, kept.finding) shouldBe listOf("", "")
        kept.notes shouldBe emptyList()
        kept.rate shouldBe 0.4
        kept.split?.asked?.setAside shouldBe eur(960.0, "960.00")
    }

    @Test
    fun `the split without a rate is the payload's alone`() {
        // when
        val panel = read(panel("split", title = "Your split", finding = "{split.setAside} is set aside")).single()

        // then
        panel.rate shouldBe null
        panel.title shouldBe "Your split"
        panel.finding shouldBe "240.00\u00A0EUR is set aside"
        panel.split shouldBe SavedSplit(
            now = SavedSplitParts(
                salary = eur(2_400.0, "2,400.00"),
                bills = eur(900.0, "900.00"),
                investments = eur(100.0, "100.00"),
                setAside = eur(240.0, "240.00"),
                spendingMoney = eur(1_160.0, "1,160.00"),
                left = eur(586.84, "586.84"),
            ),
        )
    }

    @Test
    fun `a split without a rate still needs the model's title and finding`() {
        // given
        val untitled = panel("split", finding = "{split.setAside} is set aside")
        val unworked = panel("split", title = "Your split", finding = "{split.setAside} is {nothing.here}")
        val rent = panel(
            "rows",
            title = "Rent",
            finding = "Rent was {c.1.avg} a month",
            items = listOf(item("Rent", "{c.1.avg}")),
        )

        // then: left out, and the rest read on
        read(untitled, unworked, rent).map { it.kind } shouldBe listOf("rows")
    }

    @Test
    fun `budgets are kept by name, each what it spent over the period against its limit`() {
        read(
            panel(
                "budgets",
                title = "Budgets",
                finding = "Groceries went over in {budget.1.overMonths} of {budgets.months} months",
                series = listOf("budget.1", "budget.2"),
            ),
        ) shouldBe listOf(
            SavedPanel(
                kind = "budgets",
                title = "Budgets",
                finding = "Groceries went over in 3 of 4 months",
                notes = emptyList(),
                budgets = listOf(
                    SavedBudget("Groceries", spent = eur(1_686.7, "1,686.70"), limit = eur(1_577.42, "1,577.42")),
                    SavedBudget("All spending", spent = eur(9_920.67, "9,920.67"), limit = eur(9_464.52, "9,464.52")),
                ),
            ),
        )
    }

    @Test
    fun `budgets in a month picked out are what each spent in it against its amount a month`() {
        read(
            panel(
                "budgets",
                title = "Budgets in November",
                finding = "Groceries came to {budget.1.2026-11} in {2026-11}",
                series = listOf("budget.1", "budget.2"),
                highlight = "2026-11",
            ),
        ) shouldBe listOf(
            SavedPanel(
                kind = "budgets",
                title = "Budgets in November",
                finding = "Groceries came to 332.50\u00A0EUR in November",
                notes = emptyList(),
                buckets = SampleMonths,
                highlight = 4,
                budgets = listOf(
                    SavedBudget("Groceries", spent = eur(332.5, "332.50"), limit = eur(300.0, "300.00")),
                    SavedBudget("All spending", spent = eur(2_042.66, "2,042.66"), limit = eur(1_800.0, "1,800.00")),
                ),
            ),
        )
    }

    @Test
    fun `progress is one figure against a goal of its measure`() {
        read(
            panel(
                "progress",
                title = "Spending money this month",
                finding = "{split.left} of it is left",
                items = listOf(item("Spent", "{split.spent}", "By choice")),
                against = "{split.spendingMoney}",
            ),
        ) shouldBe listOf(
            SavedPanel(
                kind = "progress",
                title = "Spending money this month",
                finding = "586.84\u00A0EUR of it is left",
                notes = emptyList(),
                items = listOf(SavedItem("Spent", eur(573.16, "573.16"), "By choice")),
                against = eur(1_160.0, "1,160.00"),
            ),
        )
    }

    @Test
    fun `an answer's sentences read the same whatever panels come with them, and none is kept of kinds not offered`() {
        // given
        val panels = arrayOf(
            panel("finding", finding = "Rent was {c.1.avg} a month"),
            panel("rows", title = "Rent", finding = "It was {c.1.avg}", items = listOf(item("Rent", "{c.1.avg}"))),
            panel("bars", title = "Shopping", finding = "Shopping peaked in {2026-11}", series = listOf("c.3")),
        )
        val withPanels = answerWith(*panels)

        // then
        readPanels(withPanels, payload, question = null, offered = emptySet()) shouldBe emptyList()
        readAnswer(withPanels, payload, question = null) shouldBe listOf("Rent was 750.00\u00A0EUR a month")
        readAnswer(withPanels, payload, question = null) shouldBe readAnswer(answerWith(), payload, question = null)
    }

    @Test
    fun `a panel kept reads the same once categories change rank, as it holds no id`() {
        // given: the answer, read over the sample and kept as the page keeps it
        val content = answerWith(
            panel(
                "shares",
                title = "Where spending went",
                finding = "The first category was {calcPct:c.1.total/spending.total} of spending",
                items = listOf(item("First", "{c.1.total}"), item("Second", "{c.2.total}")),
                against = "{spending.total}",
            ),
            panel("bars", title = "By month", finding = "It was {c.1.2026-11} in {2026-11}", series = listOf("c.1")),
        )
        val panels = readPanels(content, payload, question = null, offered = ModelsKinds)
        val saved = InsightsSample.Answer.copy(panels = panels)
        val kept = format.encodeToString(SavedAnswer.serializer(), saved)

        // when: the categories are ranked otherwise, as in a later request
        val reranked = payload.copy(
            categories = listOf(
                CategorySpending("c.1", "Groceries", listOf(210.5, 321.4, 298.1, 334.2, 332.5, 190.0)),
                CategorySpending("c.2", "Shopping", listOf(60.0, 230.0, 145.75, 281.0, 425.0, 120.0)),
                CategorySpending("c.3", "Rent", listOf(750.0, 750.0, 750.0, 750.0, 750.0, 750.0)),
            ),
        )
        val readAgain = readPanels(content, reranked, null, ModelsKinds)
        val reopened = format.decodeFromString(SavedAnswer.serializer(), kept)

        // then: read again, the same ids name another category, with its figures
        readAgain.map { panel -> panel.series.map { it.name } } shouldBe listOf(emptyList(), listOf("Groceries"))
        readAgain[0].items.map { it.value } shouldBe listOf(eur(1_686.7, "1,686.70"), eur(1_261.75, "1,261.75"))
        // and the answer kept names the first category it was read with, with its figures
        kept shouldNotContain "c.1"
        reopened shouldBe saved
        reopened.panels[0].finding shouldBe "The first category was 45.4% of spending"
        reopened.panels[0].items.map { it.value } shouldBe listOf(eur(4_500.0, "4,500.00"), eur(1_686.7, "1,686.70"))
        reopened.panels[1].series shouldBe listOf(amounts("Rent", 750.0, 750.0, 750.0, 750.0, 750.0, 750.0))
        reopened.panels[1].finding shouldBe "It was 750.00\u00A0EUR in November"
    }
}
