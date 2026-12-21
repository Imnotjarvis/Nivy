package com.nivy.insights.answer

import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedItem
import com.nivy.data.insights.SavedPanel
import com.nivy.domain.usecase.insights.BucketHabits
import com.nivy.domain.usecase.insights.BudgetFigures
import com.nivy.domain.usecase.insights.Budgets
import com.nivy.domain.usecase.insights.CategorySpending
import com.nivy.domain.usecase.insights.InsightsBucket
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.InsightsPeriod
import com.nivy.insights.InsightsSample
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.JsonObject
import org.junit.Before
import org.junit.Test
import java.util.Locale

/**
 * What leaves a panel out, one rule a test, over [InsightsSample]'s payload: each time beside a panel
 * that passes, which is kept, as the rest of the answer is.
 */
class PanelLeftOutTest {
    private val payload = InsightsSample.Payload

    @Before
    fun setUp() {
        // Amounts and shares as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    private fun read(
        vararg panels: JsonObject,
        question: String? = null,
        offered: Set<PanelKind> = PanelKind.InSharedComponents,
        over: InsightsPayload = payload,
    ): List<SavedPanel> = readPanels(answerWith(*panels), over, question, offered)

    // Rows of rent with one figure of [value].
    private fun rows(value: String) =
        panel("rows", title = "Rent", finding = "Rent was {c.1.avg} a month", items = listOf(item("Rent", value)))

    @Test
    fun `a kind that isn't one is left out`() {
        read(panel("pie", title = "Spending", finding = "Rent was {c.1.avg} a month"), RentRows) shouldBe listOf(Rent)
    }

    @Test
    fun `a kind that isn't offered is left out`() {
        val bars = panel("bars", title = "Shopping", finding = "Shopping peaked in {2026-11}", series = listOf("c.3"))
        read(bars, RentRows, offered = PanelKind.InSharedComponents - PanelKind.Bars) shouldBe listOf(Rent)
    }

    @Test
    fun `a kind offered that this reader doesn't read is left out`() {
        read(
            panel("line", title = "Saved", finding = "You saved {saved.avg} a month", series = listOf("saved")),
            panel("pace", title = "This month", finding = "You spent {soFar.spent} so far", month = "2026-12"),
            RentRows,
            offered = PanelKind.entries.toSet(),
        ) shouldBe listOf(Rent)
    }

    @Test
    fun `panels after the first 10 are left out`() {
        val eleventh = panel("finding", finding = "Spending peaked in {2026-11}")
        read(*Array(10) { RentRows }, eleventh) shouldBe List(10) { Rent }
    }

    @Test
    fun `of the findings, only the first that passes is kept`() {
        val peaked = panel("finding", finding = "Spending peaked in {2026-11}")
        val advice = panel("finding", finding = "You should spend less than {c.3.avg}")
        val keptPeaked = SavedPanel("finding", "", "Spending peaked in November", emptyList())
        val rent = panel("finding", finding = "Rent was {c.1.avg} a month")
        read(peaked, RentRows, rent) shouldBe listOf(keptPeaked, Rent)
        read(advice, RentRows, peaked, peaked) shouldBe listOf(Rent, keptPeaked)
    }

    @Test
    fun `a panel that fills a slot its kind doesn't use is left out`() {
        val rent = listOf(item("Rent", "{c.1.avg}"))
        val finding = "Rent was {c.1.avg} a month"
        val parts = listOf(item("Rent", "{c.1.total}"), item("Groceries", "{c.2.total}"))
        val whole = "{spending.total}"
        read(
            panel("finding", finding = finding, items = rent),
            panel("rows", title = "Rent", finding = finding, items = rent, series = listOf("c.1")),
            panel("rows", title = "Rent", finding = finding, items = rent, highlight = "{c.1.avg}"),
            panel("tiles", title = "Rent", finding = finding, items = rent, against = "{spending.avg}"),
            panel("split", title = "Your split", finding = finding, items = listOf(item("Salary", "{split.salary}"))),
            panel("progress", title = "Rent", finding = finding, items = rent, against = whole, month = "2026-11"),
            panel("shares", title = "Shares", finding = finding, items = parts, against = whole, change = "{c.1.avg}"),
            panel("budgets", title = "Budgets", finding = finding, series = listOf("budget.1"), rate = 0.4),
            RentRows,
            question = InsightsSample.Question,
        ) shouldBe listOf(Rent)
    }

    @Test
    fun `a panel with more or fewer figures or series than its kind allows is left out`() {
        val finding = "Rent was {c.1.avg} a month"
        val rent = { count: Int -> List(count) { item("Rent", "{c.1.avg}") } }
        read(
            panel("tiles", title = "No tiles", finding = finding),
            panel("tiles", title = "Five tiles", finding = finding, items = rent(5)),
            panel("bars", title = "No bars", finding = finding),
            panel("bars", title = "A bar", finding = finding, items = rent(1)),
            panel("bars", title = "Thirteen bars", finding = finding, items = rent(13)),
            panel("bars", title = "Two series", finding = finding, series = listOf("c.1", "c.2")),
            panel("bars", title = "Both", finding = finding, series = listOf("c.1"), items = rent(2)),
            panel("shares", title = "A part", finding = finding, items = rent(1), against = "{spending.total}"),
            panel("shares", title = "Nine parts", finding = finding, items = rent(9), against = "{spending.total}"),
            RentRows,
        ) shouldBe listOf(Rent)
        read(
            panel("shares", title = "No whole", finding = finding, items = rent(2)),
            panel("rows", title = "No rows", finding = finding),
            panel("rows", title = "Nine rows", finding = finding, items = rent(9)),
            panel("budgets", title = "No budgets", finding = finding),
            panel("budgets", title = "Nine budgets", finding = finding, series = List(9) { "budget.1" }),
            panel("progress", title = "No figure", finding = finding, against = "{spending.total}"),
            panel("progress", title = "Two figures", finding = finding, items = rent(2), against = "{spending.total}"),
            panel("progress", title = "No goal", finding = finding, items = rent(1)),
            RentRows,
        ) shouldBe listOf(Rent)
    }

    @Test
    fun `the fewest and the most a kind allows are kept`() {
        // Titles in words: a number the question doesn't hold would leave its panel out.
        val finding = "Rent was {c.1.avg} a month"
        val rent = { count: Int -> List(count) { item("Rent", "{c.1.avg}") } }
        read(
            panel("tiles", title = "A tile", finding = finding, items = rent(1)),
            panel("tiles", title = "Four tiles", finding = finding, items = rent(4)),
            panel("bars", title = "Two bars", finding = finding, items = rent(2)),
            panel("bars", title = "Twelve bars", finding = finding, items = rent(12)),
            panel("shares", title = "Two parts", finding = finding, items = rent(2), against = "{spending.total}"),
            panel("shares", title = "Eight parts", finding = finding, items = rent(8), against = "{spending.total}"),
            panel("rows", title = "A row", finding = finding, items = rent(1)),
            panel("rows", title = "Eight rows", finding = finding, items = rent(8)),
            panel("budgets", title = "A budget", finding = finding, series = listOf("budget.1")),
            panel("budgets", title = "Eight budgets", finding = finding, series = List(8) { "budget.2" }),
        ).map { it.title } shouldBe listOf(
            "A tile", "Four tiles", "Two bars", "Twelve bars", "Two parts", "Eight parts",
            "A row", "Eight rows", "A budget", "Eight budgets",
        )
    }

    @Test
    fun `bars over a series are drawn over 12 buckets at most`() {
        val finding = "Spending was the same each day"
        val bars = panel("bars", title = "Each day", finding = finding, series = listOf("spending"))
        read(bars, over = byDay(12)).map { it.title } shouldBe listOf("Each day")
        read(bars, over = byDay(13)) shouldBe emptyList()
    }

    @Test
    fun `a reference the payload sent doesn't hold leaves its panel out`() {
        val finding = "Rent was {c.1.avg} a month"
        read(
            rows("{c.99.total}"),
            panel("bars", title = "Another", finding = finding, series = listOf("c.99")),
            panel("budgets", title = "Budgets", finding = finding, series = listOf("budget.1", "budget.9")),
            panel("rows", title = "Rent", finding = "{c.99.avg} for another", items = listOf(item("A", "{c.1.avg}"))),
            RentRows,
        ) shouldBe listOf(Rent)
    }

    @Test
    fun `a value of a measure its kind doesn't take leaves its panel out`() {
        val finding = "Rent was {c.1.avg} a month"
        read(
            // A share among the parts of a whole, and a whole that's a share.
            panel(
                "shares",
                title = "Spending",
                finding = finding,
                items = listOf(item("Rent", "{c.1.total}"), item("Weekends", "{habits.weekendShare}")),
                against = "{spending.total}",
            ),
            panel(
                "shares",
                title = "Spending",
                finding = finding,
                items = listOf(item("Rent", "{c.1.total}"), item("Groceries", "{c.2.total}")),
                against = "{savedShare.total}",
            ),
            // A count set against an amount.
            panel(
                "progress",
                title = "Purchases",
                finding = finding,
                items = listOf(item("Purchases", "{habits.purchases}")),
                against = "{split.spendingMoney}",
            ),
            // Bars of an amount and a count.
            panel(
                "bars",
                title = "Habits",
                finding = finding,
                items = listOf(item("Typical", "{habits.typicalPurchase}"), item("Purchases", "{habits.purchases}")),
            ),
            // A series that's no budget's.
            panel("budgets", title = "Budgets", finding = finding, series = listOf("budget.1", "spending")),
            RentRows,
        ) shouldBe listOf(Rent)
    }

    @Test
    fun `a value is one placeholder of an amount, a share or a count, with nothing but spaces around it`() {
        read(
            rows("Rent"),
            rows("750"),
            rows(""),
            rows("{c.1.avg} {c.2.avg}"),
            rows("{c.1.avg} a month"),
            rows("{c.1.avg"),
            rows("{2026-11}"),
            rows("{habits.busiestWeekday}"),
            rows("  {c.1.avg}  "),
        ).map { panel -> panel.items.map { it.value } } shouldBe listOf(listOf(eur(750.0, "750.00")))
    }

    @Test
    fun `a value is 200 characters long at most as written, as a fact is, however deep its brackets`() {
        // By hand: 24 times 750.00 is 18,000.00, in 198 characters; 31 times would take 254.
        val longest = "{calc:" + "c.1.avg+".repeat(23) + "c.1.avg}"
        val longer = "{calc:" + "c.1.avg+".repeat(30) + "c.1.avg}"
        val deep = "{calc:" + "(".repeat(10_000) + "c.1.avg" + ")".repeat(10_000) + "}"
        read(rows(longest)).single().items.single().value shouldBe eur(18_000.0, "18,000.00")
        read(rows(longer), rows(deep), RentRows) shouldBe listOf(Rent)
    }

    @Test
    fun `a formula that can't be worked out leaves its panel out`() {
        read(
            rows("{calc:9999}"),
            rows("{calc:c.1.avg*0.4}"),
            rows("{calc:c.1.avg+habits.purchases}"),
            rows("{calcPct:c.1.avg}"),
            RentRows,
        ) shouldBe listOf(Rent)
    }

    @Test
    fun `only a bucket of the period's can be picked out, and only a figure by its value`() {
        val month = { key: String ->
            val finding = "Shopping peaked in {2026-11}"
            panel("bars", title = "Shopping", finding = finding, series = listOf("c.3"), highlight = key)
        }
        val figures = listOf(item("Rent", "{c.1.total}"), item("Groceries", "{c.2.total}"))
        read(
            month("2026-13"),
            month("2026-06"),
            month("2027-01"),
            month("November"),
            month("{c.3.2026-11}"),
            panel("bars", title = "Rent", finding = "Rent came first", items = figures, highlight = "Rent"),
            panel("bars", title = "Rent", finding = "Rent came first", items = figures, highlight = "{c.3.total}"),
            panel("bars", title = "Rent", finding = "Rent came first", items = figures, highlight = "2026-11"),
            RentRows,
        ) shouldBe listOf(Rent)
    }

    @Test
    fun `a month is a real one, not after today's, and no kind read today has one`() {
        val slots = PanelSlots(payload, question = null)
        slots.month("2026-12") shouldBe "2026-12"
        slots.month("2025-01") shouldBe "2025-01"
        listOf("2026-13", "2026-00", "2027-01", "2026-1", "2026-11-28", "November", "").forEach {
            slots.month(it).shouldBeNull()
        }
        // On Dec 17, with months that start on the 25th, this month started on Nov 25.
        PanelSlots(payload.copy(monthStartDay = 25), question = null).month("2026-12").shouldBeNull()
        val peaked = panel("finding", finding = "Spending peaked in {2026-11}", month = "2026-11")
        read(peaked, RentRows) shouldBe listOf(Rent)
    }

    @Test
    fun `a change is one amount, and no kind read today has one`() {
        val slots = PanelSlots(payload, question = null)
        slots.change("{c.1.avg}") shouldBe eur(750.0, "750.00")
        listOf("{split.setAsideShare}", "{habits.purchases}", "150", "{c.1.avg} a month").forEach {
            slots.change(it).shouldBeNull()
        }
        read(panel("finding", finding = "Rent was {c.1.avg} a month", change = "{c.1.avg}"), RentRows) shouldBe
            listOf(Rent)
    }

    @Test
    fun `a rate is above 0, 1 at most, and one the question holds`() {
        val split = { rate: Double ->
            panel("split", title = "Split", finding = "{split.setAside} set aside", rate = rate)
        }
        read(split(0.25), split(0.0), split(-0.4), RentRows, question = InsightsSample.Question) shouldBe listOf(Rent)
        read(split(1.5), RentRows, question = "What if I set aside 150%?") shouldBe listOf(Rent)
        read(split(0.4), RentRows) shouldBe listOf(Rent)
        read(split(0.4), question = "And 40 of it?").single().rate shouldBe 0.4
        PanelSlots(payload, "What if all of it, 100%?").rate(1.0) shouldBe 1.0
    }

    @Test
    fun `shares of more than their whole, below 0, or of nothing are left out`() {
        val parts = listOf(item("Rent", "{c.1.total}"), item("Groceries", "{c.2.total}"))
        val both = "c.1.total+c.2.total"
        val none = "c.1.avg-c.1.avg"
        read(
            // By hand: 4,500.00 and 1,686.70 come to 6,186.70, more than rent's 4,500.00 alone.
            panel("shares", title = "Over", finding = "Rent came first", items = parts, against = "{c.1.total}"),
            panel("shares", title = "All of it", finding = "Rent came first", items = parts, against = "{calc:$both}"),
            panel(
                "shares",
                title = "Below zero",
                finding = "Rent came first",
                items = listOf(item("Rent", "{c.1.total}"), item("Groceries", "{calc:c.2.2026-11-c.2.2026-10}")),
                against = "{spending.total}",
            ),
            panel("shares", title = "Of nothing", finding = "Rent came first", items = parts, against = "{calc:$none}"),
        ).map { it.title } shouldBe listOf("All of it")
    }

    @Test
    fun `a budget's month is picked out only where the buckets are months`() {
        val budget = { title: String, key: String ->
            val finding = "Groceries came to {budget.1.spent}"
            panel("budgets", title = title, finding = finding, series = listOf("budget.1"), highlight = key)
        }
        read(budget("A day", "2026-12-17"), budget("The days", ""), over = byDay(5)).map { it.title } shouldBe
            listOf("The days")
    }

    @Test
    fun `the split is left out where the payload has none`() {
        read(
            panel("split", title = "Your split", finding = "Rent was {c.1.avg} a month"),
            RentRows,
            over = payload.copy(split = null),
        ) shouldBe listOf(Rent)
    }

    @Test
    fun `a panel without a finding, or with one that doesn't pass, is left out`() {
        val rent = listOf(item("Rent", "{c.1.avg}"))
        read(
            panel("rows", title = "Rent", items = rent),
            panel("rows", title = "Rent", finding = "  ", items = rent),
            panel("rows", title = "Rent", finding = "You should spend less on rent", items = rent),
            panel("rows", title = "Rent", finding = "Rent rose 18% in {2026-11}", items = rent),
            panel("rows", title = "Rent", finding = "Rent was {c.1.avg}" + " and so on".repeat(20), items = rent),
            panel("finding", finding = "Consider a smaller budget"),
            RentRows,
        ) shouldBe listOf(Rent)
    }

    @Test
    fun `a panel whose title or a figure's label doesn't pass is left out`() {
        val finding = "Rent was {c.1.avg} a month"
        val rent = listOf(item("Rent", "{c.1.avg}"))
        read(
            panel("rows", finding = finding, items = rent),
            panel("rows", title = "Top 3", finding = finding, items = rent),
            panel("rows", title = "Try to cut rent", finding = finding, items = rent),
            panel("rows", title = "Rent", finding = finding, items = listOf(item("", "{c.1.avg}"))),
            panel("rows", title = "Rent", finding = finding, items = listOf(item("Top 3", "{c.1.avg}"))),
            panel("rows", title = "Rent", finding = finding, items = listOf(item("\uD83C\uDF89", "{c.1.avg}"))),
            panel("rows", title = "Rent", finding = finding, items = listOf(item("x".repeat(201), "{c.1.avg}"))),
            panel("finding", title = "Top 3", finding = finding),
            RentRows,
        ) shouldBe listOf(Rent)
    }

    @Test
    fun `a note that doesn't pass is dropped alone, and a figure's left empty`() {
        read(
            panel(
                "rows",
                title = "Rent",
                finding = "Rent was {c.1.avg} a month",
                notes = listOf("{c.99.avg} for another", "The same every month", "A third"),
                items = listOf(
                    item("A month", "{c.1.avg}", "You should pay less"),
                    item("Over the period", "{c.1.total}", "Each month alike"),
                ),
            ),
        ) shouldBe listOf(
            SavedPanel(
                kind = "rows",
                title = "Rent",
                finding = "Rent was 750.00\u00A0EUR a month",
                notes = listOf("The same every month"),
                items = listOf(
                    SavedItem("A month", eur(750.0, "750.00"), ""),
                    SavedItem("Over the period", eur(4_500.0, "4,500.00"), "Each month alike"),
                ),
            ),
        )
    }

    @Test
    fun `an answer that isn't JSON, or has no list of panels, has none`() {
        listOf(
            "",
            "Spending was highest in November",
            "{}",
            """{"facts":[]}""",
            """{"panels":{}}""",
            """{"panels":"bars"}""",
            """{"panels":null}""",
            """{"panels":[""",
            """[{"kind":"finding","finding":"Rent"}]""",
        ).forEach { content ->
            readPanels(content, payload, question = null, offered = PanelKind.InSharedComponents) shouldBe emptyList()
        }
    }

    @Test
    fun `a panel that isn't an object, or with a field of another type, is left out`() {
        val finding = """"finding": "Rent was {c.1.avg} a month""""
        listOf(
            "\"rows\"",
            "3",
            "null",
            "[]",
            """{"kind": "finding", $finding, "title": 3}""",
            """{"kind": "finding", $finding, "notes": "A note"}""",
            """{"kind": "finding", $finding, "notes": [1]}""",
            """{"kind": "finding", "finding": null}""",
            """{"kind": 1, $finding}""",
            """{"kind": "rows", "title": "Rent", $finding, "items": [3]}""",
            """{"kind": "rows", "title": "Rent", $finding, "items": [{"label": "Rent", "value": 750}]}""",
            """{"kind": "rows", "title": "Rent", $finding, "items": {"label": "Rent", "value": "{c.1.avg}"}}""",
            """{"kind": "split", "title": "Split", $finding, "rate": "0.4"}""",
            """{"kind": "split", "title": "Split", $finding, "rate": true}""",
            """{"kind": "bars", "title": "Rent", $finding, "series": ["c.1", null]}""",
            """{"kind": "bars", "title": "Rent", $finding, "series": ["c.1"], "highlight": 4}""",
        ).forEach { malformed ->
            val content = """{"panels": [$malformed, $RentRows]}"""
            readPanels(content, payload, InsightsSample.Question, PanelKind.InSharedComponents) shouldBe listOf(Rent)
        }
    }

    @Test
    fun `a field missing reads as empty, one the reader doesn't know is ignored, and a code fence too`() {
        val content = """
            ```json
            {"panels": [
              {"kind": "finding", "finding": "Rent was {c.1.avg} a month", "mood": "calm"},
              {"kind": "rows", "title": "Rent", "finding": "Rent was {c.1.avg} a month",
               "items": [{"label": "Rent", "value": "{c.1.avg}", "color": "red"}]}
            ]}
            ```
        """.trimIndent()
        readPanels(content, payload, question = null, offered = PanelKind.InSharedComponents) shouldBe listOf(
            SavedPanel("finding", "", "Rent was 750.00\u00A0EUR a month", emptyList()),
            Rent,
        )
    }

    // The sample's last [days] days, a total a day: 40.00 spent each day, all of it on groceries, of
    // a 300.00 budget a month.
    private fun byDay(days: Int): InsightsPayload {
        val first = InsightsSample.Today.minusDays(days - 1L)
        val each = { value: Double -> List(days) { value } }
        val buckets = List(days) { index ->
            val day = first.plusDays(index.toLong())
            InsightsBucket(day.toString(), "Dec ${day.dayOfMonth}", day, day, day < InsightsSample.Today, whole = true)
        }
        val groceries = BudgetFigures("budget.1", "Groceries", 300.0, 300.0 * days / 31, 40.0 * days, 0, each(40.0))
        return payload.copy(
            period = InsightsPeriod(first, InsightsSample.Today),
            grouping = InsightsGrouping.Day,
            buckets = buckets,
            income = each(0.0),
            spending = each(40.0),
            bucketHabits = BucketHabits(List(days) { 1 }, each(40.0), each(0.0), each(40.0)),
            categories = listOf(CategorySpending("c.1", "Groceries", each(40.0))),
            budgets = Budgets(months = 0, items = listOf(groceries)),
        )
    }

    private companion object {
        // Rows of rent, as a model writes them and as they're kept.
        val RentRows = panel(
            "rows",
            title = "Rent",
            finding = "Rent was {c.1.avg} a month",
            items = listOf(item("Rent", "{c.1.avg}")),
        )
        val Rent = SavedPanel(
            kind = "rows",
            title = "Rent",
            finding = "Rent was 750.00\u00A0EUR a month",
            notes = emptyList(),
            items = listOf(SavedItem("Rent", eur(750.0, "750.00"), "")),
        )
    }
}
