package com.nivy.insights.answer

import com.nivy.data.insights.SavedFact
import com.nivy.insights.InsightsSample
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Before
import org.junit.Test
import java.util.Locale

class AnswerReaderTest {
    private val payload = InsightsSample.Payload

    @Before
    fun setUp() {
        // Amounts and shares as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    private fun read(vararg facts: Pair<String, List<String>>, question: String? = null): List<SavedFact>? =
        readAnswer(answer(*facts), payload, question)

    private fun answer(vararg facts: Pair<String, List<String>>): String = buildJsonObject {
        put(
            "facts",
            buildJsonArray {
                facts.forEach { (text, notes) ->
                    add(
                        buildJsonObject {
                            put("text", text)
                            put("notes", JsonArray(notes.map(::JsonPrimitive)))
                        },
                    )
                }
            },
        )
    }.toString()

    private fun fact(text: String, vararg notes: String) = text to notes.toList()

    @Test
    fun `the phone writes each figure, an amount with its code after it on the same line`() {
        read(
            fact(
                "Spending was highest in {2026-11}, at {spending.2026-11}",
                "{spending.avg} a month on average",
            ),
            fact("You saved {savedShare.avg} of your income", "{habits.purchases} purchases by choice"),
        ) shouldBe listOf(
            SavedFact(
                "Spending was highest in November, at 2,042.66\u00A0EUR",
                listOf("1,826.78\u00A0EUR a month on average"),
            ),
            SavedFact("You saved 25.8% of your income", listOf("301 purchases by choice")),
        )
    }

    @Test
    fun `a calc is an amount, a calcPct a share to its tenth`() {
        read(
            fact(
                "Setting aside 40% of your salary is {calc:split.salary*0.4} a month",
                "{calcPct:split.setAside/split.salary} now",
            ),
            question = "What if I set aside 40% of my salary?",
        ) shouldBe listOf(
            SavedFact("Setting aside 40% of your salary is 960.00\u00A0EUR a month", listOf("10.0% now")),
        )
    }

    @Test
    fun `a formula's number is one the question holds, as typed or as a percent's fraction, or 12 for a year`() {
        read(fact("Spending was {calc:9999}")).shouldBeNull()
        read(fact("Set aside {calc:split.salary*0.4}")).shouldBeNull()
        val setAside = "What if I set aside 40%?"
        read(fact("Set aside {calc:split.salary*0.4}"), question = setAside)?.single()?.text shouldBe
            "Set aside 960.00\u00A0EUR"
        read(fact("Set aside {calc:split.salary*0.5}"), question = setAside).shouldBeNull()
        read(fact("Groceries would be {calc:c.2.avg+150}"), question = "And with 150 more on groceries?")
            ?.single()?.text shouldBe "Groceries would be 471.55\u00A0EUR"
        read(fact("A year of spending is {calc:spending.avg*12}"))?.single()?.text shouldBe
            "A year of spending is 21,921.36\u00A0EUR"
        read(fact("Spending was {calc:spending.avg+12}")).shouldBeNull()
    }

    @Test
    fun `a formula works only with values that go together, and comes out as its placeholder writes`() {
        listOf(
            "Spending was {calc:habits.purchases+split.salary}",
            "Spending was {calc:split.salary*spending.avg}",
            "Purchases came to {calc:habits.purchases}",
            "Set aside {calc:split.setAsideShare}",
            "The salary was {calcPct:split.salary}",
            "The salary was {calcPct:split.salary*3} of it",
        ).forEach { text -> read(fact(text), question = "3 times?").shouldBeNull() }
        read(
            fact("Spending rose by {calc:spending.2026-11-spending.2026-10} in {2026-11}"),
            fact("Shopping was {calcPct:(c.3.2026-11-c.3.2026-10)/(spending.2026-11-spending.2026-10)} of the rise"),
            fact("Shopping was {calcPct:c.3.2026-11/spending.2026-11} of it"),
            fact("A purchase by choice was {calc:habits.chosen/habits.purchases} on average"),
            fact("That's {calcPct:0.15-split.setAsideShare} more of the salary than now"),
            question = "What if I set aside 15%?",
        ) shouldBe listOf(
            SavedFact("Spending rose by 313.10\u00A0EUR in November", emptyList()),
            SavedFact("Shopping was 46.0% of the rise", emptyList()),
            SavedFact("Shopping was 20.8% of it", emptyList()),
            SavedFact("A purchase by choice was 16.65\u00A0EUR on average", emptyList()),
            SavedFact("That's 5.0% more of the salary than now", emptyList()),
        )
    }

    @Test
    fun `a count series' point is written whole, and is never added to an amount`() {
        // By hand from the sample: November's 1,232.66 by choice over its 62 purchases is 19.88 each,
        // and its 62 purchases are 105.1% of October's 59.
        read(
            fact("You made {purchases.2026-11} purchases by choice in {2026-11}", "{typical.2026-11} the typical one"),
            fact("Each was {calc:chosen.2026-11/purchases.2026-11} on average"),
            fact("That's {calcPct:purchases.2026-11/purchases.2026-10} of the month before's"),
            fact("Spending and purchases came to {calc:spending.2026-11+purchases.2026-11}"),
            fact("Purchases less spending by choice came to {calc:purchases.2026-11-chosen.2026-11}"),
            fact("Purchases came to {calc:purchases.2026-11}"),
        ) shouldBe listOf(
            SavedFact("You made 62 purchases by choice in November", listOf("16.50\u00A0EUR the typical one")),
            SavedFact("Each was 19.88\u00A0EUR on average", emptyList()),
            SavedFact("That's 105.1% of the month before's", emptyList()),
        )
    }

    @Test
    fun `the sample answer holds the figures its payload works out to`() {
        // By hand from the sample: 40% of 2,400.00 is 960.00, leaving 2,400.00 less 900.00 of bills,
        // 100.00 of investments and the 960.00, 440.00. Groceries and shopping over the 4 finished
        // months, August to November: 321.55 and 270.44 a month, 591.99. Saved: 2,462.50 of income
        // less 1,826.78 of spending, 635.72 a month, 25.8% of the income.
        InsightsSample.Answer.facts shouldBe listOf(
            SavedFact(
                "Setting aside 40% of your salary is 960.00\u00A0EUR a month",
                listOf("240.00\u00A0EUR a month now, 10.0%"),
            ),
            SavedFact("That leaves 440.00\u00A0EUR of spending money a month", listOf("1,160.00\u00A0EUR a month now")),
            SavedFact(
                "Groceries and shopping came to 591.99\u00A0EUR a month on average",
                listOf("151.99\u00A0EUR more than 440.00\u00A0EUR"),
            ),
            SavedFact("You saved 635.72\u00A0EUR a month on average", listOf("25.8% of your income")),
        )
    }

    @Test
    fun `what a share set aside leaves, less what's spent of it, is written below zero with its minus`() {
        // By hand: 2,400.00 of salary less 900.00 of bills, 100.00 of investments and the 960.00 40%
        // sets aside leaves 440.00 of spending money; 520.00 spent of it is 80.00 more than that.
        val split = checkNotNull(payload.split).copy(spent = 520.0, left = 640.0, leftADay = 45.71)
        val leaves = "split.salary-split.bills-split.investments-split.salary*0.4"
        readAnswer(
            answer(
                fact("Setting aside 40% leaves {calc:$leaves} of spending money"),
                fact("Less what's spent of it, that's {calc:$leaves-split.spent}"),
            ),
            payload.copy(split = split),
            question = "What if I set aside 40% of my salary?",
        ) shouldBe listOf(
            SavedFact("Setting aside 40% leaves 440.00\u00A0EUR of spending money", emptyList()),
            SavedFact("Less what's spent of it, that's -80.00\u00A0EUR", emptyList()),
        )
    }

    @Test
    fun `a share, a count and words are written as they are kept`() {
        val line = "{habits.weekendShare} on weekends, {habits.noSpendDays} days without, " +
            "busiest on {habits.busiestWeekday}"
        read(fact(line))?.single()?.text shouldBe "41.2% on weekends, 23 days without, busiest on Saturday"
    }

    @Test
    fun `a fact with a placeholder the phone can't write goes, with its notes`() {
        read(
            fact("Spending peaked at {spending.max}", "{spending.avg} on average"),
            fact("Rent was {c.1.avg} a month"),
            fact("It was {calc:spending.avg/0} a day"),
            fact("Shopping was {c.3.avg"),
            fact("Spending was {spending.avg}}"),
        ) shouldBe listOf(SavedFact("Rent was 750.00\u00A0EUR a month", emptyList()))
    }

    @Test
    fun `a note that can't be written goes on its own`() {
        read(fact("Rent was {c.1.avg} a month", "{c.9.avg} for another", "The same every month")) shouldBe listOf(
            SavedFact("Rent was 750.00\u00A0EUR a month", listOf("The same every month")),
        )
    }

    @Test
    fun `a number typed outside a placeholder goes, unless the question has it`() {
        val facts = arrayOf(
            fact("Spending rose by 18% in {2026-11}"),
            fact("Setting aside 40% leaves {calc:split.salary-split.salary*0.4}"),
            fact("Over 1,000 a month went to rent and groceries"),
            fact("Rent was {c.1.avg} a month", "About 3 times groceries"),
        )
        read(*facts) shouldBe listOf(SavedFact("Rent was 750.00\u00A0EUR a month", emptyList()))
        read(*facts, question = "Can I set aside 40% and keep 1000 a month?") shouldBe listOf(
            SavedFact("Setting aside 40% leaves 1,440.00\u00A0EUR", emptyList()),
            SavedFact("Over 1,000 a month went to rent and groceries", emptyList()),
            SavedFact("Rent was 750.00\u00A0EUR a month", emptyList()),
        )
    }

    @Test
    fun `a fact that gives advice goes, whatever its case`() {
        listOf(
            "You should spend less than {c.3.avg}",
            "Consider a smaller budget",
            "I recommend cutting {c.3}",
            "We suggest setting more aside",
            "We'd advise against it",
            "That's not realistic",
            "Try to keep it under {spending.avg}",
            "You could set more aside",
            "You MIGHT keep {calc:split.salary*0.1}",
            "It's worth it",
            "Ideally, more goes aside",
        ).forEach { text -> read(fact(text)).shouldBeNull() }
    }

    @Test
    fun `only whole words count as advice`() {
        read(
            fact("Shopping took a considerable share, {calcPct:c.3.total/spending.total}"),
            fact("Spending shouldered {spending.avg} a month"),
        )?.map { it.text } shouldBe listOf(
            "Shopping took a considerable share, 12.7%",
            "Spending shouldered 1,826.78\u00A0EUR a month",
        )
    }

    @Test
    fun `emoji and exclamation marks are taken out, and the period at a line's end`() {
        read(
            fact("Great news! You saved {saved.avg} a month 🎉.", "That's {savedShare.avg} of your income."),
            fact("Spending fell 📉 in {2026-12}."),
            fact("Rent was {c.1.avg} a month. Every month."),
        ) shouldBe listOf(
            SavedFact("Great news You saved 635.72\u00A0EUR a month", listOf("That's 25.8% of your income")),
            SavedFact("Spending fell in December", emptyList()),
            SavedFact("Rent was 750.00\u00A0EUR a month. Every month", emptyList()),
        )
    }

    @Test
    fun `a line with nothing left goes`() {
        read(fact("🎉!", "Fine"), fact("Rent was {c.1.avg}", "💸.")) shouldBe listOf(
            SavedFact("Rent was 750.00\u00A0EUR", emptyList()),
        )
    }

    @Test
    fun `up to 10 facts, each with up to 2 notes, each up to 200 characters`() {
        val facts = (1..12).map { fact("Rent was {c.1.avg} a month", "a", "b", "c") }.toTypedArray()
        val read = read(*facts)!!
        read shouldHaveSize MaxFacts
        read.first().notes shouldBe listOf("a", "b")

        val long = "Rent was {c.1.avg} a month" + " and so on".repeat(20)
        read(fact(long), fact("Rent was {c.1.avg} a month", "Long ${"x".repeat(MaxChars)}", "Short")) shouldBe listOf(
            SavedFact("Rent was 750.00\u00A0EUR a month", listOf("Short")),
        )
    }

    @Test
    fun `what else the answer holds is ignored`() {
        val content = """{"summary":"Hi","facts":[{"text":"Rent was {c.1.avg} a month","notes":[],"mood":"good"}]}"""
        readAnswer(content, payload, question = null) shouldBe listOf(
            SavedFact("Rent was 750.00\u00A0EUR a month", emptyList()),
        )
    }

    @Test
    fun `a fact without notes, or with notes that aren't text, keeps what it can`() {
        val content = """{"facts":[{"text":"Rent was {c.1.avg}"},{"text":3},""" +
            """{"text":"Groceries","notes":[1,"Each month"]}]}"""
        readAnswer(content, payload, question = null) shouldBe listOf(
            SavedFact("Rent was 750.00\u00A0EUR", emptyList()),
            SavedFact("Groceries", listOf("Each month")),
        )
    }

    @Test
    fun `an answer in a code fence is read`() {
        val content = "```json\n" + answer(fact("Rent was {c.1.avg}")) + "\n```"
        readAnswer(content, payload, question = null)?.single()?.text shouldBe "Rent was 750.00\u00A0EUR"
    }

    @Test
    fun `no answer to read without facts`() {
        listOf(
            "",
            "Spending was highest in November",
            "{}",
            """{"facts":{}}""",
            """{"facts":[]}""",
            """["Rent"]""",
            Json.encodeToString(JsonArray.serializer(), JsonArray(emptyList())),
        ).forEach { readAnswer(it, payload, question = null).shouldBeNull() }
        read(fact("You should save more"), fact("Spending was 2000")).shouldBeNull()
    }
}
