package com.nivy.insights.answer

import io.kotest.matchers.shouldBe
import org.junit.Test

/** The amounts a question holds, hidden in it and in what its answer repeats of them. */
class TypedAmountsTest {
    @Test
    fun `an amount is hidden however it's typed, its currency kept`() {
        "Can I spend 5,000 EUR?".hidden() shouldBe "Can I spend **** EUR?"
        "Can I spend 5.000,00 eur?".hidden() shouldBe "Can I spend **** eur?"
        "Can I spend 5k this month?".hidden() shouldBe "Can I spend **** this month?"
        "Can I spend five thousand EUR?".hidden() shouldBe "Can I spend **** EUR?"
        "Can I still reach 30,000, or 2000?".hidden() shouldBe "Can I still reach ****, or ****?"
    }

    @Test
    fun `a small one is hidden with a currency beside it, a symbol or a code, before or after it`() {
        "Is \u20AC15 a day, 12.50 \u20AC or EUR 20 too much?".hidden() shouldBe
            "Is \u20AC**** a day, **** \u20AC or EUR **** too much?"
        "And 50 USD?".hidden() shouldBe "And **** USD?"
        // also before an answer has its currency
        "And 50 EUR?".hidden(currency = "") shouldBe "And **** EUR?"
    }

    @Test
    fun `a percent, a year, a date and a small number stay`() {
        listOf(
            "What if I spent 40% less, or 120 percent more?",
            "What did 2025 cost, and November 2026?",
            "What did I spend from 28.11.2026, in 3 months, on 2 cars and half a boat?",
        ).forEach { it.hidden() shouldBe it }
    }

    @Test
    fun `an answer's words hide the typed amounts alone, whichever way they're written`() {
        // given
        val typed = TypedAmounts("How long until I've saved 5.000 EUR, in 2026?", "EUR")

        // then
        typed.hiddenIn("Saving 5,000 takes 7.9 months, and 5k is 12.4% more") shouldBe
            "Saving **** takes 7.9 months, and **** is 12.4% more"
        // 5.000 isn't 5
        "In 5 months, by May 5, after 62 purchases in 2026".let { typed.hiddenIn(it) shouldBe it }
    }

    private fun String.hidden(currency: String = "EUR") = TypedAmounts(this, currency).hiddenIn(this)
}
