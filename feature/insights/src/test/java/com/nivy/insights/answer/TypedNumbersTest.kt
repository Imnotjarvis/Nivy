package com.nivy.insights.answer

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.insights.answer.Measure.Amount
import com.nivy.insights.answer.Measure.Count
import com.nivy.insights.answer.Measure.Factor
import com.nivy.insights.answer.Measure.Share
import com.nivy.insights.answer.Measure.Typed
import com.nivy.insights.answer.Measure.Whole
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.util.Locale

/** What the person typed in a question, however they typed it. */
class TypedNumbersTest {
    @Test
    fun `an amount is the same with either marks for its thousands and its cents, in thousands or in words`() {
        listOf(
            "5000", "5,000", "5.000", "5,000.00", "5.000,00", "5k", "5 K", "5 thousand", "five thousand",
        ).forEach { amount ->
            val typed = TypedNumbers(listOf("Can I spend $amount EUR?"))
            typed.measuresOf(5_000.0) shouldBe setOf(Typed, Amount, Count)
            typed.holdAllOf("Yes, 5,000 fits, and so does 5k") shouldBe true
            typed.holdAllOf("Yes, 5,500 fits") shouldBe false
        }
        TypedNumbers(listOf("And 12,50 a day?")).measuresOf(12.5) shouldBe setOf(Typed, Amount, Count)
        // and a decimal is never a bigger number
        TypedNumbers(listOf("And 1.5?")).run { measuresOf(15.0) + measuresOf(1_500.0) }.shouldBeEmpty()
        TypedNumbers(listOf("And 0.125?", "And 0,125?")).measuresOf(125.0).shouldBeEmpty()
    }

    @Test
    fun `a percent is a share, or what that much more or less scales by, never an amount`() {
        listOf("40%", "40 %", "40 percent", "40 per cent").forEach { percent ->
            val typed = TypedNumbers(listOf("What if I spent $percent more?"))
            typed.measuresOf(0.4) shouldBe setOf(Typed, Share)
            listOf(40.0, 1.4, 0.6).map(typed::measuresOf) shouldBe List(3) { setOf(Typed) }
        }
        TypedNumbers(listOf("What if I spent 40 more?")).measuresOf(1.4).shouldBeEmpty()
    }

    @Test
    fun `half is what multiplies or divides by it, and only the question's numbers are read in words`() {
        val typed = TypedNumbers(listOf("What if I spent Half as much for two years?"))
        listOf(0.5, 2.0).map { Typed in typed.measuresOf(it) } shouldBe listOf(true, true)
        typed.holdAllOf("In 2 years, three budgets") shouldBe true
        typed.measuresOf(3.0).shouldBeEmpty()
    }

    @Test
    fun `whatever the question, the calendar's numbers scale, 1 is a whole, and no other is anything`() {
        val typed = TypedNumbers(emptyList())
        listOf(12.0, 52.0, 365.0, 7.0).map(typed::measuresOf) shouldBe List(4) { setOf(Factor) }
        typed.measuresOf(1.0) shouldBe setOf(Whole)
        listOf(2.0, 30.0).flatMap(typed::measuresOf).shouldBeEmpty()
    }

    @Test
    fun `a percent in an answer is one the person typed as a percent`() {
        listOf("40%", "40 %", "40 percent", "40 per cent").forEach { percent ->
            val typed = TypedNumbers(listOf("What if I set aside $percent?"))
            listOf("40%", "40 percent", "40 per cent", "40").map { typed.holdAllOf("At $it") } shouldBe
                List(4) { true }
        }
        TypedNumbers(listOf("What if I cut food by 50 a month?")).run {
            holdAllOf("Food took 50% of it") shouldBe false
            holdAllOf("Food took 50 of it") shouldBe true
        }
        // the first of two in one breath too
        listOf("10 or 20%", "10-20 %", "10, 15 or 20 percent", "10 to 20%").forEach { percents ->
            TypedNumbers(listOf("Should I set aside $percents?")).run {
                holdAllOf("At 10% it's less than at 20%") shouldBe true
                // and it may still be an amount
                measuresOf(10.0) shouldBe setOf(Typed, Amount, Count)
            }
        }
        TypedNumbers(listOf("If I save 300, is that 20%?")).holdAllOf("Yes, 300%") shouldBe false
    }

    @Test
    fun `a bare number of 100 or less after a percent may be one too, and so on from one question to the next`() {
        // given
        val typed = TypedNumbers(listOf("What if I set aside 20%?", "And 30?", "And 40?"))

        // then
        listOf("30%", "30 percent", "40%", "30").map { typed.holdAllOf("Setting aside $it") } shouldBe List(4) { true }
        listOf(0.3, 0.4).map(typed::measuresOf) shouldBe List(2) { setOf(Typed, Share) }
        listOf(1.3, 0.7, 1.4, 0.6).map(typed::measuresOf) shouldBe List(4) { setOf(Typed) }
        // and may still be an amount
        typed.measuresOf(30.0) shouldBe setOf(Typed, Amount, Count)
        // in one question too, but not before a percent, nor over 100, which ends it
        TypedNumbers(listOf("20% or maybe 30?")).holdAllOf("At 30%") shouldBe true
        TypedNumbers(listOf("And 30?", "What if I set aside 20%?")).holdAllOf("At 30%") shouldBe false
        TypedNumbers(listOf("What about 20%?", "And 1,200?", "And 30?")).run {
            listOf("1,200%", "30%").map { holdAllOf("At $it") } shouldBe List(2) { false }
        }
    }

    @Test
    fun `an amount of money is never a percent, nor is a bare number after it`() {
        listOf(
            "50 a month", "50 a week", "50 a day", "50 a year", "50 per month", "50/month",
            "50 EUR", "50 eur", "50\u20AC", "\u20AC50", "50 euros", "50 USD",
        ).forEach { amount ->
            withClue(amount) {
                TypedNumbers(listOf("What if I set aside 20%?", "And $amount?", "And 30?"), currency = "EUR").run {
                    listOf("50%", "30%").map { holdAllOf("That's $it") } shouldBe List(2) { false }
                    listOf(0.5, 0.3).map(::measuresOf) shouldBe List(2) { setOf(Typed) }
                    listOf(1.5, 1.3).flatMap(::measuresOf).shouldBeEmpty()
                    measuresOf(50.0) shouldBe setOf(Typed, Amount, Count)
                }
            }
        }
        // before a percent too
        TypedNumbers(listOf("What if I save \u20AC50 or 20%?")).holdAllOf("At 50%") shouldBe false
        TypedNumbers(listOf("What if I cut food by 50 a month?")).holdAllOf("It's 50% of it") shouldBe false
    }

    @Test
    fun `a slider's amount is never a percent, and comes between no two numbers typed`() {
        // given: it was at 50 as "And 30?" was asked
        val typed = TypedNumbers(listOf("What if I set aside 20%?", "And 30?"), set = listOf(50.0, 1_250.5))

        // then
        listOf("30%", "50", "1,250.5").map { typed.holdAllOf("At $it") } shouldBe List(3) { true }
        typed.holdAllOf("At 50%") shouldBe false
        typed.measuresOf(50.0) shouldBe setOf(Typed, Amount, Count)
        // and as nobody typed it, it's written in the format chosen
        typed.respelledIn("At 1250.5", NumberDisplayFormat.COMMA) shouldBe "At 1250,5"
    }

    @Test
    fun `each percent of two in one breath counts in a formula too`() {
        listOf("10 or 20%", "10 vs 20%", "10 vs. 20%", "10/20%", "10% or 20?", "10% or 20%").forEach { percents ->
            withClue(percents) {
                TypedNumbers(listOf("What if I cut groceries by $percents?")).run {
                    listOf(0.1, 0.2).map(::measuresOf) shouldBe List(2) { setOf(Typed, Share) }
                    listOf(0.9, 1.1, 0.8, 1.2).map(::measuresOf) shouldBe List(4) { setOf(Typed) }
                    holdAllOf("10% less, or 20%") shouldBe true
                }
            }
        }
        TypedNumbers(listOf("10 or 20%?")).measuresOf(10.0) shouldBe setOf(Typed, Amount, Count)
    }

    @Test
    fun `thousands set apart by a gap are one number, and may be two`() {
        listOf("5 000", "5\u00A0000", "5\u202F000", "5'000", "5\u2019000").forEach { amount ->
            withClue(amount) {
                TypedNumbers(listOf("How long to save $amount?")).run {
                    measuresOf(5_000.0) shouldBe setOf(Typed, Amount, Count)
                    listOf(amount, "5,000", "5k").map { holdAllOf("Saving $it") } shouldBe List(3) { true }
                    // as typed it stays, and written by the model it goes by the format
                    listOf(amount, "5,000").map { respelledIn(it, NumberDisplayFormat.COMMA) } shouldBe
                        listOf(amount, "5.000")
                }
            }
        }
        listOf("1 234,56", "1'234.56", "1\u202F234,56").forEach { amount ->
            TypedNumbers(listOf("And $amount?")).measuresOf(1_234.56) shouldBe setOf(Typed, Amount, Count)
        }
        // either, where a gap may part two numbers
        TypedNumbers(listOf("Can I buy 3 500 EUR phones?")).run {
            listOf(3.0, 500.0, 3_500.0).map(::measuresOf) shouldBe List(3) { setOf(Typed, Amount, Count) }
        }
        TypedNumbers(listOf("Can I buy 3 phones of 500 EUR?")).holdAllOf("Yes, 3 500 EUR phones") shouldBe true
        // and two, where three digits don't follow it
        TypedNumbers(listOf("And 2 30, or 2025 300?")).run {
            listOf(2.0, 30.0, 2_025.0, 300.0).map(::measuresOf) shouldBe List(4) { setOf(Typed, Amount, Count) }
            listOf(230.0, 2_025_300.0).flatMap(::measuresOf).shouldBeEmpty()
        }
    }

    @Test
    fun `the digits of any script are read as numbers, in the question and in the answer`() {
        // given: 5,000 and 300, in the digits Arabic is written in
        val typed = TypedNumbers(listOf("\u0665\u066C\u0660\u0660\u0660 or \u0663\u0660\u0660?"))

        // then
        listOf(5_000.0, 300.0).map(typed::measuresOf) shouldBe List(2) { setOf(Typed, Amount, Count) }
        typed.holdAllOf("5,000, 300 and \u0663\u0660\u0660") shouldBe true
        typed.holdAllOf("It was \u0667\u0665\u0660") shouldBe false
        TypedNumbers(emptyList()).holdAllOf("It was \u0667\u0665\u0660") shouldBe false
    }

    @Test
    fun `an amount is of millions, or in words, as people say it`() {
        mapOf(
            "1.5 million" to 1_500_000.0,
            "1,5 million" to 1_500_000.0,
            "1.5M" to 1_500_000.0,
            "\u0661\u066B\u0665 million" to 1_500_000.0,
            "8.2 million" to 8_200_000.0,
            "3 mln" to 3_000_000.0,
            "2 bn" to 2_000_000_000.0,
            "20 grand" to 20_000.0,
            "2 lakh" to 200_000.0,
            "1.5 crore" to 15_000_000.0,
            "12,34,567" to 1_234_567.0,
            "fifty" to 50.0,
            "seventy-five" to 75.0,
            "a hundred" to 100.0,
            "twelve hundred" to 1_200.0,
            "twenty-five hundred" to 2_500.0,
            "two hundred and fifty thousand" to 250_000.0,
            "five hundred thousand" to 500_000.0,
            "a million" to 1_000_000.0,
            "one million two hundred thousand" to 1_200_000.0,
            "One crore twenty lakh" to 12_000_000.0,
        ).forEach { (amount, value) ->
            withClue(amount) {
                TypedNumbers(listOf("How long until I've saved $amount EUR?")).run {
                    measuresOf(value) shouldBe setOf(Typed, Amount, Count)
                    holdAllOf("Saving $amount, or ${"%,.0f".format(Locale.US, value)}") shouldBe true
                    holdAllOf("Saving ${"%,.0f".format(Locale.US, value + 1)}") shouldBe false
                }
            }
        }
        TypedNumbers(listOf("What if I set aside twenty percent?")).run {
            measuresOf(0.2) shouldBe setOf(Typed, Share)
            holdAllOf("At 20%") shouldBe true
        }
        // the first of two in one breath too
        TypedNumbers(listOf("Should I set aside ten or twenty percent?")).holdAllOf("At 10%") shouldBe true
    }

    @Test
    fun `an m may be for millions, or for meters, minutes or months`() {
        listOf("5 m", "5m").forEach { typed ->
            TypedNumbers(listOf("What of $typed?")).run {
                listOf(5.0, 5_000_000.0).map(::measuresOf) shouldBe List(2) { setOf(Typed, Amount, Count) }
                holdAllOf("In 5 months, or 5 m") shouldBe true
            }
        }
    }

    @Test
    fun `numbers in words beside each other stay as many as they are`() {
        mapOf(
            "between two and three hundred" to listOf(2.0, 300.0),
            "between two and three thousand" to listOf(2.0, 3_000.0),
            "two five hundred EUR phones" to listOf(2.0, 500.0),
            "twenty and five hundred" to listOf(20.0, 500.0),
            // one or two, as with a gap
            "between one hundred and two hundred" to listOf(100.0, 200.0),
            "between one thousand and twenty five thousand" to listOf(1_000.0, 25_000.0),
            "five hundred and two thousand" to listOf(500.0, 2_000.0, 502_000.0),
        ).forEach { (amounts, values) ->
            withClue(amounts) {
                TypedNumbers(listOf("Can I pay $amounts?")).run {
                    values.map(::measuresOf) shouldBe values.map { setOf(Typed, Amount, Count) }
                    listOf(5.0, 500.0, 700.0, 2_500.0, 5_000.0)
                        .filter { Amount in measuresOf(it) && it !in values }.shouldBeEmpty()
                }
            }
        }
    }

    @Test
    fun `an amount an answer spells out is checked from a hundred up, as one in digits is`() {
        // given: numbers in words of the person's own, and none
        val typed = TypedNumbers(listOf("What did I pay for two cars over three years?"))

        // then
        listOf(
            "about seven hundred euros",
            "a thousand",
            "Seven Hundred and Fifty",
            "two hundred",
            "one million",
        ).forEach { amount ->
            withClue(amount) {
                listOf(typed, TypedNumbers(emptyList())).map { it.holdAllOf("Rent was $amount") } shouldBe
                    List(2) { false }
            }
        }
        // but a smaller one is a count more often than not, and a whole that shares are of is no amount
        listOf(
            "In twelve months, or twenty-four",
            "One hundred percent of rent",
            "Every hundred",
            "9 of each hundred",
        ).forEach { withClue(it) { TypedNumbers(listOf("And 9?")).holdAllOf(it) shouldBe true } }
        // one the person gave stays, however they typed it
        listOf("700", "seven hundred", "0.7k").forEach { amount ->
            TypedNumbers(listOf("Is $amount a lot for rent?")).holdAllOf("Yes, seven hundred is") shouldBe true
        }
        TypedNumbers(listOf("Is 500 or 2000 a lot?")).holdAllOf("Between five hundred and two thousand") shouldBe true
    }

    @Test
    fun `a date holds as it's typed, and none of its parts does`() {
        val typed = TypedNumbers(listOf("Since 28.11.2026?"))
        typed.holdAllOf("Since 28.11.2026") shouldBe true
        typed.holdAllOf("On the 28") shouldBe false
    }
}
