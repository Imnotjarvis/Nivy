package com.nivy.insights.answer

import com.nivy.insights.answer.Measure.Amount
import com.nivy.insights.answer.Measure.Count
import com.nivy.insights.answer.Measure.Factor
import com.nivy.insights.answer.Measure.Share
import com.nivy.insights.answer.Measure.Typed
import com.nivy.insights.answer.Measure.Whole
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.Test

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
        listOf("0.125", "0,125").map { TypedNumbers(listOf("And $it?")).measuresOf(125.0) } shouldBe List(2) { emptySet() }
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
    fun `a date holds as it's typed, and none of its parts does`() {
        val typed = TypedNumbers(listOf("Since 28.11.2026?"))
        typed.holdAllOf("Since 28.11.2026") shouldBe true
        typed.holdAllOf("On the 28") shouldBe false
    }
}
