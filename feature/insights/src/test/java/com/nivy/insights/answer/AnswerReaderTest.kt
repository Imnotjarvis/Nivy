package com.nivy.insights.answer

import com.nivy.data.insights.AnswerRole
import com.nivy.insights.InsightsSample
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** The sentences the reader keeps, over [InsightsSample]'s payload, and what leaves one out. */
class AnswerReaderTest {
    private val payload = InsightsSample.Payload

    @Before
    fun setUp() {
        // Amounts and shares as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    private fun read(vararg sentences: JsonObject, question: String? = null): AnswerWords =
        readAnswer(answerOf(sentences.toList()), payload, question)

    // The lines of reasons alone, each of one of the [texts].
    private fun lines(vararg texts: String, question: String? = null): List<String> =
        read(*texts.map { sentence(it) }.toTypedArray(), question = question).lines

    private fun line(text: String, question: String? = null): String? = lines(text, question = question).singleOrNull()

    @Test
    fun `the phone writes each figure, an amount with its code after it on the same line`() {
        lines(
            "Spending was highest in {2026-11}, at {spending.2026-11}",
            "You saved {savedShare.avg} of your income",
            "{habits.purchases} purchases by choice",
        ) shouldBe listOf(
            "Spending was highest in November, at 2,042.66\u00A0EUR",
            "You saved 25.8% of your income",
            "301 purchases by choice",
        )
    }

    @Test
    fun `a calc is an amount, a calcPct a share to its tenth`() {
        lines(
            "Setting aside 40% of your salary is {calc:split.salary*0.4} a month",
            "{calcPct:split.setAside/split.salary} now",
            question = "What if I set aside 40% of my salary?",
        ) shouldBe listOf("Setting aside 40% of your salary is 960.00\u00A0EUR a month", "10.0% now")
    }

    @Test
    fun `a formula's number is one the question holds, as typed or as a percent's fraction, or 12 for a year`() {
        line("Spending was {calc:9999}").shouldBeNull()
        line("Set aside {calc:split.salary*0.4}").shouldBeNull()
        val setAside = "What if I set aside 40%?"
        line("Set aside {calc:split.salary*0.4}", question = setAside) shouldBe "Set aside 960.00\u00A0EUR"
        line("Set aside {calc:split.salary*0.5}", question = setAside).shouldBeNull()
        line("Groceries would be {calc:c.2.avg+150}", question = "And with 150 more on groceries?") shouldBe
            "Groceries would be 471.55\u00A0EUR"
        line("A year of spending is {calc:spending.avg*12}") shouldBe "A year of spending is 21,921.36\u00A0EUR"
        line("Spending was {calc:spending.avg+12}").shouldBeNull()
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
        ).forEach { text -> line(text, question = "3 times?").shouldBeNull() }
        lines(
            "Spending rose by {calc:spending.2026-11-spending.2026-10} in {2026-11}",
            "Shopping was {calcPct:(c.3.2026-11-c.3.2026-10)/(spending.2026-11-spending.2026-10)} of the rise",
            "Shopping was {calcPct:c.3.2026-11/spending.2026-11} of it",
            "A purchase by choice was {calc:habits.chosen/habits.purchases} on average",
            "That's {calcPct:0.15-split.setAsideShare} more of the salary than now",
            question = "What if I set aside 15%?",
        ) shouldBe listOf(
            "Spending rose by 313.10\u00A0EUR in November",
            "Shopping was 46.0% of the rise",
            "Shopping was 20.8% of it",
            "A purchase by choice was 16.65\u00A0EUR on average",
            "That's 5.0% more of the salary than now",
        )
    }

    @Test
    fun `a count series' point is written whole, and is never added to an amount`() {
        // By hand from the sample: November's 1,232.66 by choice over its 62 purchases is 19.88 each,
        // and its 62 purchases are 105.1% of October's 59.
        lines(
            "You made {purchases.2026-11} purchases by choice in {2026-11}, the typical one {typical.2026-11}",
            "Each was {calc:chosen.2026-11/purchases.2026-11} on average",
            "That's {calcPct:purchases.2026-11/purchases.2026-10} of the month before's",
            "Spending and purchases came to {calc:spending.2026-11+purchases.2026-11}",
            "Purchases less spending by choice came to {calc:purchases.2026-11-chosen.2026-11}",
            "Purchases came to {calc:purchases.2026-11}",
        ) shouldBe listOf(
            "You made 62 purchases by choice in November, the typical one 16.50\u00A0EUR",
            "Each was 19.88\u00A0EUR on average",
            "That's 105.1% of the month before's",
        )
    }

    @Test
    fun `a share, a count and words are written as they are kept`() {
        line(
            "{habits.weekendShare} on weekends, {habits.noSpendDays} days without, busiest on {habits.busiestWeekday}",
        ) shouldBe "41.2% on weekends, 23 days without, busiest on Saturday"
    }

    @Test
    fun `the answer itself comes first, wherever the model wrote it, and the rest as they come`() {
        read(
            sentence("Rent was {c.1.avg} a month"),
            sentence("What a car costs", AnswerRole.Missing),
            sentence("You save {saved.avg} a month on average", AnswerRole.Answer),
            sentence("That's {savedShare.avg} of your income"),
        ) shouldBe AnswerWords(
            lines = listOf(
                "You save 635.72\u00A0EUR a month on average",
                "Rent was 750.00\u00A0EUR a month",
                "What a car costs",
                "That's 25.8% of your income",
            ),
            leftOut = false,
        )
    }

    @Test
    fun `without an answer, what's missing comes first`() {
        read(
            sentence("You save {saved.avg} a month on average"),
            sentence("These totals don't say what a car costs", AnswerRole.Missing),
        ) shouldBe AnswerWords(
            lines = listOf(
                "These totals don't say what a car costs",
                "You save 635.72\u00A0EUR a month on average",
            ),
            leftOut = false,
        )
    }

    @Test
    fun `an answer that doesn't pass is said to be left out, and what came with it stays`() {
        val reason = sentence("You save {saved.avg} a month on average")
        val kept = AnswerWords(listOf("You save 635.72\u00A0EUR a month on average"), leftOut = true)
        read(sentence("Yes, you'd still save plenty", AnswerRole.Answer), reason) shouldBe kept
        read(sentence("Yes, about 300 a month", AnswerRole.Missing), reason) shouldBe kept
        // and with nothing else to show
        read(sentence("Yes, you'd still save plenty", AnswerRole.Answer)) shouldBe
            AnswerWords(emptyList(), leftOut = true)
    }

    @Test
    fun `a sentence without a figure of the totals goes, a month's name being none, but for what's missing`() {
        read(
            sentence("You spend less than most people"),
            sentence("Spending was highest in {2026-11}"),
            sentence("The busiest day is {habits.busiestWeekday}"),
            sentence("These totals don't say what a car costs", AnswerRole.Missing),
        ).lines shouldBe listOf("These totals don't say what a car costs")
    }

    @Test
    fun `a sentence whose formula comes out below zero goes, as its words were written the other way round`() {
        // By hand: 2,400.00 of salary less 900.00 of bills, 100.00 of investments and the 960.00 40%
        // sets aside leaves 440.00 of spending money, 133.16 less than the 573.16 spent.
        val leaves = "split.salary-split.bills-split.investments-split.salary*0.4"
        lines(
            "Setting aside 40% leaves {calc:$leaves} of spending money",
            "That's {calc:$leaves-split.spent} more than was spent",
            "That's {calc:split.spent-($leaves)} less than was spent",
            "{calcPct:split.setAsideShare-savedShare.avg} of it more than you save",
            question = "What if I set aside 40% of my salary?",
        ) shouldBe listOf(
            "Setting aside 40% leaves 440.00\u00A0EUR of spending money",
            "That's 133.16\u00A0EUR less than was spent",
        )
    }

    @Test
    fun `a figure below zero is written with its minus`() {
        val overspent = payload.copy(split = payload.split?.copy(spent = 1_240.0, left = -80.0))
        val left = answerOf(listOf(sentence("{split.left} of the spending money is left")))
        readAnswer(left, overspent, question = null).lines shouldBe
            listOf("-80.00\u00A0EUR of the spending money is left")
    }

    @Test
    fun `a sentence with a placeholder the phone can't write goes`() {
        lines(
            "Spending peaked at {spending.max}, {spending.avg} on average",
            "Rent was {c.1.avg} a month",
            "It was {calc:spending.avg/0} a day",
            "Shopping was {c.3.avg",
            "Spending was {spending.avg}}",
        ) shouldBe listOf("Rent was 750.00\u00A0EUR a month")
    }

    @Test
    fun `a number typed outside a placeholder goes, unless the question has it`() {
        val texts = arrayOf(
            "Spending rose by 18% to {spending.2026-11}",
            "Setting aside 40% leaves {calc:split.salary-split.salary*0.4}",
            "Over 1,000 a month went to rent, {c.1.avg}, and groceries",
            "Rent was {c.1.avg} a month",
        )
        lines(*texts) shouldBe listOf("Rent was 750.00\u00A0EUR a month")
        lines(*texts, question = "Can I set aside 40% and keep 1000 a month?") shouldBe listOf(
            "Setting aside 40% leaves 1,440.00\u00A0EUR",
            "Over 1,000 a month went to rent, 750.00\u00A0EUR, and groceries",
            "Rent was 750.00\u00A0EUR a month",
        )
    }

    @Test
    fun `without a question a sentence of advice goes, whatever its case`() {
        listOf(
            "You should spend less than {c.3.avg}",
            "Consider a budget below {c.3.avg}",
            "I recommend cutting {c.3.avg}",
            "We suggest setting more than {split.setAside} aside",
            "We'd advise against {c.3.avg}",
            "{c.3.avg} is not realistic",
            "Try to keep it under {spending.avg}",
            "You could set more than {split.setAside} aside",
            "You MIGHT keep {calc:split.salary*0.1}",
            "{c.3.avg} is worth it",
            "Ideally, more than {split.setAside} goes aside",
        ).forEach { text -> line(text).shouldBeNull() }
    }

    @Test
    fun `asked a question, a sentence may say what the person could do, with the figures it rests on`() {
        // By hand from the sample: shopping, 270.44 a month, saves 124.69 at September's 145.75, and
        // groceries, 321.55, save 21.55 within their 300.00, 146.24 in all, 53.76 less than 200.
        val shopping = "c.3.avg-c.3.2026-09"
        val groceries = "c.2.avg-budget.1.amount"
        read(
            sentence("You could save {calc:$shopping+$groceries} of it on shopping and groceries", AnswerRole.Answer),
            sentence("Shopping at {2026-09}'s level, {c.3.2026-09}, saves {calc:$shopping} a month"),
            sentence("Groceries within their {budget.1.amount} budget save {calc:$groceries} a month"),
            sentence("That leaves {calc:200-($shopping+$groceries)} to find in your other spending"),
            question = "Where could I save 200 EUR more a month?",
        ) shouldBe AnswerWords(
            lines = listOf(
                "You could save 146.24\u00A0EUR of it on shopping and groceries",
                "Shopping at September's level, 145.75\u00A0EUR, saves 124.69\u00A0EUR a month",
                "Groceries within their 300.00\u00A0EUR budget save 21.55\u00A0EUR a month",
                "That leaves 53.76\u00A0EUR to find in your other spending",
            ),
            leftOut = false,
        )
    }

    @Test
    fun `only whole words count as advice`() {
        lines(
            "Shopping took a considerable share, {calcPct:c.3.total/spending.total}",
            "Spending shouldered {spending.avg} a month",
        ) shouldBe listOf(
            "Shopping took a considerable share, 12.7%",
            "Spending shouldered 1,826.78\u00A0EUR a month",
        )
    }

    @Test
    fun `emoji and exclamation marks are taken out, and the period at a line's end`() {
        lines(
            "Great news! You saved {saved.avg} a month 🎉.",
            "Spending fell 📉 to {spending.2026-12} in {2026-12}.",
            "Rent was {c.1.avg} a month. Every month.",
        ) shouldBe listOf(
            "Great news You saved 635.72\u00A0EUR a month",
            "Spending fell to 1,493.16\u00A0EUR in December",
            "Rent was 750.00\u00A0EUR a month. Every month",
        )
    }

    @Test
    fun `a sentence with nothing left goes`() {
        read(sentence("Rent was {c.1.avg}"), sentence("🎉!", AnswerRole.Missing)).lines shouldBe
            listOf("Rent was 750.00\u00A0EUR")
    }

    @Test
    fun `up to 5 sentences, each up to 200 characters as the model wrote it`() {
        val rent = "Rent was {c.1.avg} a month"
        lines(*Array(12) { rent }) shouldBe List(5) { "Rent was 750.00\u00A0EUR a month" }
        val full = rent.padEnd(MaxChars, 'x')
        line(full) shouldBe full.replace("{c.1.avg}", "750.00\u00A0EUR")
        line(full + "x").shouldBeNull()
    }

    @Test
    fun `what else the answer holds is ignored, and a role the schema doesn't have counts as a reason`() {
        val rent = "Rent was 750.00\u00A0EUR a month"
        listOf(
            """{"summary":"Hi","answer":[{"text":"Rent was {c.1.avg} a month","role":"reason","mood":"good"}]}""",
            """{"answer":[{"text":"Rent was {c.1.avg} a month","role":"aside"}]}""",
            """{"answer":[{"text":"Rent was {c.1.avg} a month"},{"text":3,"role":"reason"},{},"Rent"]}""",
        ).forEach { readAnswer(json(it), payload, question = null) shouldBe AnswerWords(listOf(rent), leftOut = false) }
    }

    @Test
    fun `an answer without a list of sentences has none`() {
        listOf("{}", """{"answer":{}}""", """{"answer":"Rent"}""", """{"answer":null}""", """{"answer":[]}""")
            .forEach { readAnswer(json(it), payload, question = null).lines.shouldBeEmpty() }
    }

    private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject
}
