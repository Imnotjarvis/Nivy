package com.nivy.insights.answer

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.data.insights.AnswerRole
import com.nivy.insights.InsightsSample
import com.nivy.insights.scene.made
import com.nivy.insights.scene.part
import com.nivy.insights.scene.root
import com.nivy.insights.scene.written
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.JsonObject
import org.junit.After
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

    @After
    fun tearDown() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    private fun read(vararg sentences: JsonObject, question: String? = null): List<String> =
        readSentences(replyOf(sentences.toList()), payload, question)

    // The lines of reasons alone, each of one of the [texts].
    private fun lines(vararg texts: String, question: String? = null): List<String> =
        read(*texts.map { sentence(it) }.toTypedArray(), question = question)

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
    fun `every number is written in the format chosen, the months the balance lasts too`() {
        // given
        val asked = "How long until I've saved 5,000 EUR?"
        val answer = arrayOf(
            "Spending was {spending.2026-11}, {calcPct:c.3.2026-11/spending.2026-11} of it on shopping",
            "The balance lasts {balance.monthsCovered} months",
            "Saving 5,000 takes {calcCount:5000/saved.avg} months",
            "What you save pays the loan back in {calcCount:loans.owe/saved.avg} months",
        )
        lines(*answer, question = asked) shouldBe listOf(
            "Spending was 2,042.66\u00A0EUR, 20.8% of it on shopping",
            "The balance lasts 4.7 months",
            "Saving 5,000 takes 7.9 months",
            "What you save pays the loan back in 5 months",
        )

        // when
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA

        // then: the 5,000 is the question's own, as the person typed it
        lines(*answer, question = asked) shouldBe listOf(
            "Spending was 2.042,66\u00A0EUR, 20,8% of it on shopping",
            "The balance lasts 4,7 months",
            "Saving 5,000 takes 7,9 months",
            "What you save pays the loan back in 5 months",
        )
    }

    @Test
    fun `a number of the question's is in the format chosen however the model spells it, or as the person typed it`() {
        // given
        val takes = "Saving 5,000 takes {calcCount:5000/saved.avg} months"
        val asked = listOf("5000", "5k", "5.000", "5,000").map { "How long until I've saved $it EUR?" }
        // By hand from the sample: 1,234.50 of the 2,400.00 salary is 51.4%.
        val decimal = "1,234.5, or 1234.5, is {calcPct:1234.5/split.salary} of your salary"
        val decimals = listOf("1234,50", "1.234,5", "1234.5").map { "How much of my salary is $it EUR?" }

        listOf(NumberDisplayFormat.PHONE, NumberDisplayFormat.POINT).forEach { format ->
            // when
            AppNumberFormat.chosen = format

            // then: as the model spells them
            asked.map { line(takes, it) } shouldBe List(4) { "Saving 5,000 takes 7.9 months" }
            decimals.map { line(decimal, it) } shouldBe List(3) { "1,234.5, or 1234.5, is 51.4% of your salary" }
        }

        // when
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA

        // then
        asked.map { line(takes, it) } shouldBe
            List(3) { "Saving 5.000 takes 7,9 months" } + "Saving 5,000 takes 7,9 months"
        decimals.map { line(decimal, it) } shouldBe
            List(2) { "1.234,5, or 1234,5, is 51,4% of your salary" } + "1.234,5, or 1234.5, is 51,4% of your salary"
        // and one the model spells as Europe does, already
        line("Saving 5.000 takes {calcCount:5000/saved.avg} months", asked.first()) shouldBe
            "Saving 5.000 takes 7,9 months"
    }

    @Test
    fun `a number that may be either of two of the question's is the larger, spelled in the format chosen`() {
        // given
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA
        val asked = listOf("Can I save 5000 EUR in 5 months?", "Can I save 5k in five months?")

        // then: 5.000 is never a five, which 5,000 would read as
        asked.forEach { question ->
            line("Saving 5.000 in 5 months takes {saved.avg}", question) shouldBe
                "Saving 5.000 in 5 months takes 635,72\u00A0EUR"
            line("Saving 5,000 in 5 months takes {saved.avg}", question) shouldBe
                "Saving 5.000 in 5 months takes 635,72\u00A0EUR"
        }
        // and a part of one is never its thousands
        line("At 0.125 of {saved.avg}", "What if I kept 0,125 of what I save?") shouldBe
            "At 0,125 of 635,72\u00A0EUR"
    }

    @Test
    fun `a number in a name of the totals' stays as it's spelled whichever format is chosen`() {
        // given: Shopping named Car 2.0, and a question with a 2 of its own
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA
        val categories = payload.categories.map { if (it.id == "c.3") it.copy(name = "Car 2.0") else it }
        val sentences = listOf(sentence("Of the 5,000, Car 2.0 took {c.3.avg}, over 2.0 months, and Car 2.0 stays"))

        // then
        readSentences(
            reply = replyOf(sentences),
            payload = payload.copy(categories = categories),
            question = "Can I spend 5000 EUR on it in 2 months?",
        ) shouldBe listOf("Of the 5.000, Car 2.0 took 270,44\u00A0EUR, over 2,0 months, and Car 2.0 stays")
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
    fun `a calcCount is how many, to its tenth where it isn't whole`() {
        // By hand from the sample: November's 62 purchases less October's 59, and the 3,200.00 owed and
        // the 5,000 asked over the 635.72 saved a month, 5.03 and 7.87.
        lines(
            "You made {calcCount:purchases.2026-11-purchases.2026-10} more purchases in {2026-11}",
            "What you save pays the loan back in {calcCount:loans.owe/saved.avg} months",
            "Saving 5,000 takes {calcCount:5000/saved.avg} months",
            "You save {calcCount:saved.avg} a month",
            question = "How long until I've saved 5,000 EUR?",
        ) shouldBe listOf(
            "You made 3 more purchases in November",
            "What you save pays the loan back in 5 months",
            "Saving 5,000 takes 7.9 months",
        )
    }

    @Test
    fun `an amount the question holds goes with the totals', and a percent is none`() {
        // By hand from the sample: 200 of the 635.72 saved a month is 31.46%, the 8,450.00 there is of
        // 30,000 is 28.17%, and 300 over the 14 days left is 21.43 each.
        lines(
            "200 is {calcPct:200/saved.avg} of what you save",
            "You have {calcPct:balance.now/30000} of 30,000",
            "300 lasts the month at {calc:300/split.daysLeft} a day",
            "40% is {calcPct:40/saved.avg} of what you save",
            question = "Can I spend 200 or 300 EUR, keep 40% and still reach 30,000?",
        ) shouldBe listOf(
            "200 is 31.5% of what you save",
            "You have 28.2% of 30,000",
            "300 lasts the month at 21.43\u00A0EUR a day",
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
        ) shouldBe listOf(
            "You save 635.72\u00A0EUR a month on average",
            "Rent was 750.00\u00A0EUR a month",
            "What a car costs",
            "That's 25.8% of your income",
        )
    }

    @Test
    fun `without an answer, what's missing comes first`() {
        read(
            sentence("You save {saved.avg} a month on average"),
            sentence("These totals don't say what a car costs", AnswerRole.Missing),
        ) shouldBe listOf(
            "These totals don't say what a car costs",
            "You save 635.72\u00A0EUR a month on average",
        )
    }

    @Test
    fun `where the answer itself doesn't pass, the first sentence that does leads, and with none there's none`() {
        val reason = sentence("You save {saved.avg} a month on average")
        val leads = listOf("You save 635.72\u00A0EUR a month on average")
        read(sentence("Yes, you'd still save plenty", AnswerRole.Answer), reason) shouldBe leads
        read(sentence("Yes, about 300 a month", AnswerRole.Missing), reason) shouldBe leads
        read(sentence("Yes, you'd still save plenty", AnswerRole.Answer)).shouldBeEmpty()
    }

    @Test
    fun `a sentence rests on a figure, a name or a date of the totals, but for what's missing`() {
        read(
            sentence("You spend less than most people"),
            sentence("Spending was highest in {2026-11}"),
            sentence("The busiest day is {habits.busiestWeekday}"),
            sentence("These totals don't say what a car costs", AnswerRole.Missing),
        ) shouldBe listOf(
            "These totals don't say what a car costs",
            "Spending was highest in November",
            "The busiest day is Saturday",
        )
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
        val left = replyOf(listOf(sentence("{split.left} of the spending money is left")))
        readSentences(left, overspent, question = null) shouldBe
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
    fun `an amount spelled out in words goes too, but in a name of the totals'`() {
        // given: Shopping named Hundred Acres
        val categories = payload.categories.map { if (it.id == "c.3") it.copy(name = "Hundred Acres") else it }
        val sentences = listOf(
            sentence("In {2026-11} rent was about seven hundred euros"),
            sentence("In two months, Hundred Acres took {calc:c.3.avg*12/52}"),
            sentence("One hundred percent of rent was paid in {2026-11}"),
        )

        // then
        readSentences(replyOf(sentences), payload.copy(categories = categories), "And over two years?") shouldBe listOf(
            "In two months, Hundred Acres took 62.41\u00A0EUR",
            "One hundred percent of rent was paid in November",
        )
    }

    @Test
    fun `a number in a name or a date of the totals' stays as it's typed, and no other`() {
        // given: Shopping named Car 2, and its biggest purchase on Nov 28
        val categories = payload.categories.map { if (it.id == "c.3") it.copy(name = "Car 2") else it }
        val sentences = listOf(
            sentence("Car 2 took {c.3.avg} a month"),
            sentence("Car 3 took {c.3.avg} a month"),
            sentence("The biggest purchase was on Nov 28, {habits.biggest}"),
            sentence("The biggest purchase was on Nov 27, {habits.biggest}"),
        )

        // then
        readSentences(replyOf(sentences), payload.copy(categories = categories), question = null) shouldBe listOf(
            "Car 2 took 270.44\u00A0EUR a month",
            "The biggest purchase was on Nov 28, 289.00\u00A0EUR",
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
        ) shouldBe listOf(
            "You could save 146.24\u00A0EUR of it on shopping and groceries",
            "Shopping at September's level, 145.75\u00A0EUR, saves 124.69\u00A0EUR a month",
            "Groceries within their 300.00\u00A0EUR budget save 21.55\u00A0EUR a month",
            "That leaves 53.76\u00A0EUR to find in your other spending",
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
        read(sentence("Rent was {c.1.avg}"), sentence("🎉!", AnswerRole.Missing)) shouldBe
            listOf("Rent was 750.00\u00A0EUR")
    }

    @Test
    fun `up to 5 sentences, each up to 200 characters as the page shows it, and 600 as the model typed it`() {
        val rent = "Rent was 750.00\u00A0EUR a month"
        lines(*Array(12) { "Rent was {c.1.avg} a month" }) shouldBe List(5) { rent }
        val full = rent.padEnd(MaxChars, 'x')
        line(full.replace("750.00\u00A0EUR", "{c.1.avg}")) shouldBe full
        line(full.replace("750.00\u00A0EUR", "{c.1.avg}") + "x").shouldBeNull()
        // By hand: 30 times 16 more characters are 511 in all, and 40 times 671.
        fun typed(times: Int) = "Rent was {calc:c.1.avg" + "+c.1.avg-c.1.avg".repeat(times) + "} a month"
        line(typed(30)) shouldBe rent
        line(typed(40)).shouldBeNull()
    }

    @Test
    fun `what else a sentence holds is ignored, and a role the model wasn't given counts as a reason`() {
        // given: a sentence that isn't words, and one without any
        val rent = """"text":"Rent was {c.1.avg} a month""""
        val reply = listOf(
            made("a1"),
            written(
                "a1",
                root("s1", "s2", "s3", "s4", "s5"),
                part("s1", "Sentence", """$rent,"role":"reason","mood":"good""""),
                part("s2", "Sentence", """$rent,"role":"aside""""),
                part("s3", "Sentence", rent),
                part("s4", "Sentence", """"text":3,"role":"reason""""),
                part("s5", "Sentence"),
            ),
        ).joinToString("\n")

        // then
        readSentences(reply, payload, question = null) shouldBe List(3) { "Rent was 750.00\u00A0EUR a month" }
    }

    @Test
    fun `a reply without a sentence has none, whatever else is in it`() {
        val items = listOf(item("Rent", "{c.1.avg}"))
        val rent = panel("rows", title = "Rent", finding = "It was {c.1.avg}", items = items)
        listOf("", "Rent was high", "{}", made("a1"), replyOf(emptyList()), replyOf(emptyList(), listOf(rent)))
            .forEach { readSentences(it, payload, question = null).shouldBeEmpty() }
    }
}
