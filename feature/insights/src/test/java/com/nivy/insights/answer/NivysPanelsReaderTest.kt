package com.nivy.insights.answer

import com.nivy.data.insights.PanelFiller
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedPanel
import com.nivy.data.insights.SavedValue
import com.nivy.insights.InsightsSample
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Before
import org.junit.Test
import java.util.Locale

/**
 * The kinds Nivy fills, as they're read over [InsightsSample]'s payload: the month and the amounts the
 * model gives where a kind takes them, and nothing else it wrote. What they show isn't the reader's:
 * the screens that lend them work it out.
 */
class NivysPanelsReaderTest {
    private val payload = InsightsSample.Payload

    @Before
    fun setUp() {
        // Amounts as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    private fun read(vararg panels: JsonObject, question: String? = null): List<SavedPanel> =
        readPanels(answerWith(*panels), payload, question, offered = PanelKind.entries.toSet())

    // What a What if tries, as it's read from [change], asked with the [question]; null left out.
    private fun change(change: String, question: String? = null): SavedValue? =
        read(panel("whatIfSavings", change = change), question = question).singleOrNull()?.change

    @Test
    fun `every kind Nivy fills is kept by its kind alone, when the model gives nothing for it`() {
        PanelKind.entries.filter { it.filledBy == PanelFiller.Nivy }.forEach { kind ->
            read(panel(kind.key)) shouldBe listOf(nivys(kind.key))
        }
    }

    @Test
    fun `whatever words the model wrote on one are ignored, even those that wouldn't pass`() {
        read(
            panel("line", title = "Net worth", finding = "It grew to {balance.now}", notes = listOf("Since {2026-07}")),
            panel("calendar", title = "Top 3", finding = "You should spend less", notes = listOf("{nothing.here}")),
        ) shouldBe listOf(nivys("line"), nivys("calendar"))
    }

    @Test
    fun `a slot one doesn't use is ignored, whatever it holds`() {
        read(
            panel(
                "outlook",
                series = listOf("spending", "c.99"),
                items = listOf(item("Rent", "750")),
                highlight = "2026-13",
                against = "{c.1.avg}",
                month = "2026-11",
                rate = 0.9,
                change = "150",
            ),
            // A month where only an amount is taken, and an amount where only a month is.
            panel("pressure", month = "November", change = "{c.1.avg}"),
            panel("dailyBars", month = "2026-11", change = "150"),
        ) shouldBe listOf(
            nivys("outlook"),
            nivys("pressure").copy(change = eur(750.0, "750.00")),
            nivys("dailyBars").copy(month = "2026-11"),
        )
    }

    @Test
    fun `a field of another type on one is ignored where it's not one it uses, and leaves it out where it is`() {
        val content = """
            {"panels": [
              {"kind": "shift", "title": 3, "finding": null, "notes": "A note", "series": "c.1", "rate": "0.4"},
              {"kind": "pace", "month": 11},
              {"kind": "room", "change": 250},
              {"kind": "punchCard"}
            ]}
        """
        val json = Json.parseToJsonElement(content).jsonObject
        readPanels(json, payload, question = "What about 250?", offered = PanelKind.entries.toSet()) shouldBe
            listOf(nivys("shift"), nivys("punchCard"))
    }

    @Test
    fun `a month is one up to today's, and one that doesn't read leaves its panel out`() {
        read(
            panel("monthBalance", month = "2026-11"),
            panel("dailyBars", month = " 2026-12 "),
            panel("pace", month = "2025-01"),
            panel("pace", month = "2027-01"),
            panel("pace", month = "2026-13"),
            panel("pace", month = "November"),
            panel("pace", month = "{2026-11}"),
            // Left empty: what it shows then is the screen's to say.
            panel("pace", month = "  "),
        ) shouldBe listOf(
            nivys("monthBalance").copy(month = "2026-11"),
            nivys("dailyBars").copy(month = "2026-12"),
            nivys("pace").copy(month = "2025-01"),
            nivys("pace"),
        )
    }

    @Test
    fun `a change typed in the question is an amount in the payload's currency, up or down`() {
        val question = "What if I spent 250 less a month, or 3,000 on 2 trips?"
        change("{calc:250}", question) shouldBe eur(250.0, "250.00")
        change("{calc:-250}", question) shouldBe eur(-250.0, "-250.00")
        change("{calc:3000*2}", question) shouldBe eur(6_000.0, "6,000.00")
        change("{calc:3,000}", question) shouldBe eur(3_000.0, "3,000.00")
        change(" {calc: - 250 } ", question) shouldBe eur(-250.0, "-250.00")
    }

    @Test
    fun `an amount typed for a year is one for a month by the 12 months in it, and the other way around`() {
        // By hand: 1,200.00 less a year is 100.00 less a month, and 50.00 a month is 600.00 a year.
        change("{calc:-1200/12}", "What if I spent 1,200 less a year?") shouldBe eur(-100.0, "-100.00")
        change("{calc:50*12}", "Can I afford a gym at 50 a month?") shouldBe eur(600.0, "600.00")
    }

    @Test
    fun `an amount of the payload's, or a share of one, is a change as it is`() {
        val question = "What if I cut spending by 10% of my salary?"
        change("{split.salary}") shouldBe eur(2_400.0, "2,400.00")
        change("{calc:-c.3.avg}") shouldBe eur(-270.44, "-270.44")
        change("{calc:split.salary*0.1}", question) shouldBe eur(240.0, "240.00")
        change("{calc:c.3.avg+100}", "What if shopping rose by 100?") shouldBe eur(370.44, "370.44")
        // 12 months' worth, as a factor
        change("{calc:c.1.avg*12}") shouldBe eur(9_000.0, "9,000.00")
    }

    @Test
    fun `a number the question doesn't hold is no change, nor is 12 alone, words or a share`() {
        val question = "What if I spent 250 less a month?"
        listOf(
            "{calc:300}",
            "{calc:250+50}",
            "{calc:12}",
            "{calc:12*12}",
            "{calc:250+12}",
            "250",
            "-250",
            "{250}",
            "{calc:250} less",
            "{calc:250} {calc:250}",
            "{calc:250",
            "{calcPct:250}",
            "{split.setAsideShare}",
            "{habits.purchases}",
            "{2026-11}",
            "{c.99.avg}",
        ).forEach { change(it, question).shouldBeNull() }
        change("{calc:250}").shouldBeNull()
    }

    @Test
    fun `a percent the question holds is no amount by itself, only of one`() {
        val question = "What if I spent 10% less, and 40 more on groceries?"
        change("{calc:10}", question).shouldBeNull()
        change("{calc:-0.1}", question).shouldBeNull()
        change("{calc:-10/12}", question).shouldBeNull()
        listOf("10 %", "10 percent", "10 Per cent").forEach { percent ->
            change("{calc:-10}", "What if I spent $percent less?").shouldBeNull()
        }
        // 10% of 1,826.78 a month, then of the 40 typed on its own, and that 40
        change("{calc:-spending.avg*0.1}", question) shouldBe eur(-182.68, "-182.68")
        change("{calc:40*0.1}", question) shouldBe eur(4.0, "4.00")
        change("{calc:40}", question) shouldBe eur(40.0, "40.00")
        change("{calc:10}", "10% less, or 10 less?") shouldBe eur(10.0, "10.00")
    }

    @Test
    fun `a purchase has its price, and the floor savings keep to, each an amount as a change is`() {
        val question = "Can I afford a 3,000 car if I keep 1000.50 aside?"
        read(
            panel("room", change = "{calc:3000}", against = "{calc:1000.50}"),
            panel("room", change = "{calc:3000}", against = "{balance.now}"),
            panel("room", change = "{calc:3000}"),
            panel("room", against = "{calc:3000}"),
            panel("room", change = "{calc:3000}", against = "{calc:500}"),
            panel("room", change = "{calc:500}", against = "{calc:3000}"),
            question = question,
        ) shouldBe listOf(
            nivys("room").copy(change = eur(3_000.0, "3,000.00"), against = eur(1_000.5, "1,000.50")),
            nivys("room").copy(change = eur(3_000.0, "3,000.00"), against = eur(8_450.0, "8,450.00")),
            nivys("room").copy(change = eur(3_000.0, "3,000.00")),
            nivys("room").copy(against = eur(3_000.0, "3,000.00")),
        )
    }

    @Test
    fun `an amount is 200 characters long at most as written, as a sentence is`() {
        // By hand: 24 times 250 is 6,000, in 102 characters; 60 times would take 246.
        val question = "And 250?"
        change("{calc:" + "250+".repeat(23) + "250}", question) shouldBe eur(6_000.0, "6,000.00")
        change("{calc:" + "250+".repeat(59) + "250}", question).shouldBeNull()
    }

    @Test
    fun `a number the question holds is an amount nowhere else, in a sentence or a panel the model fills`() {
        // given
        val question = "What if I spent 250 less a month?"
        val finding = "Rent was {c.1.avg} a month"
        val sentence = sentence("Rent was {c.1.avg}, that's {calc:250} less")

        // then
        readAnswer(answerOf(listOf(sentence)), payload, question).lines shouldBe emptyList()
        read(
            panel("finding", finding = "That's {calc:250} less"),
            panel("rows", title = "Less", finding = finding, items = listOf(item("Less", "{calc:250}"))),
            panel(
                "progress",
                title = "Less",
                finding = finding,
                items = listOf(item("Rent", "{c.1.avg}")),
                against = "{calc:250}",
            ),
            question = question,
        ) shouldBe emptyList()
    }

    @Test
    fun `one that isn't offered is left out, as no screen has it ready`() {
        val content = answerWith(panel("line"), panel("calendar"))
        readPanels(content, payload, question = null, offered = ModelsKinds + PanelKind.Calendar) shouldBe
            listOf(nivys("calendar"))
    }

    // A panel of a kind Nivy fills, as the reader keeps it before its screen fills it: no words, no data.
    private fun nivys(kind: String) = SavedPanel(kind = kind, title = "", finding = "", notes = emptyList())
}
