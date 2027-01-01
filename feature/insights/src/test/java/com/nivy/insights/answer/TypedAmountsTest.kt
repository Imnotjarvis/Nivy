package com.nivy.insights.answer

import com.nivy.insights.amountsHidden
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test
import java.util.Locale

/** The amounts a question holds, hidden in it and in what its answer repeats of them. */
class TypedAmountsTest {
    private val phoneLanguage = Locale.getDefault()

    @After
    fun tearDown() {
        Locale.setDefault(phoneLanguage)
        AppNumberFormat.phoneLanguage = Locale::getDefault
    }

    @Test
    fun `an amount is hidden however it's typed, its currency kept`() {
        "Can I spend 5,000 EUR?".hidden() shouldBe "Can I spend **** EUR?"
        "Can I spend 5.000,00 eur?".hidden() shouldBe "Can I spend **** eur?"
        "Can I spend 5k this month?".hidden() shouldBe "Can I spend **** this month?"
        "Can I spend five thousand EUR?".hidden() shouldBe "Can I spend **** EUR?"
        "Can I still reach 30,000, or 2000?".hidden() shouldBe "Can I still reach ****, or ****?"
    }

    @Test
    fun `its thousands can be set apart by a space or an apostrophe, or as India does`() {
        "Can I spend 12 000 on a car?".hidden() shouldBe "Can I spend **** on a car?"
        "Can I spend 12\u202F300,50 EUR?".hidden() shouldBe "Can I spend **** EUR?"
        "Can I spend 12\u00A0300, or 12'300?".hidden() shouldBe "Can I spend ****, or ****?"
        "Can I spend 1\u2019250\u2019000.50 CHF?".hidden() shouldBe "Can I spend **** CHF?"
        "Can I spend 12,34,567 INR?".hidden() shouldBe "Can I spend **** INR?"
        // a year and what follows it aren't one number
        "In 2025 300 went on fuel".hidden() shouldBe "In 2025 **** went on fuel"
    }

    @Test
    fun `it can be of millions, or in words`() {
        "How long until I've saved 1.5 million EUR?".hidden() shouldBe "How long until I've saved **** EUR?"
        "And 2M, 1.2m EUR, 3 mln or 5 grand?".hidden() shouldBe "And ****, **** EUR, **** or ****?"
        "And twenty thousand?".hidden() shouldBe "And ****?"
        "And two hundred and fifty thousand EUR, or a million?".hidden() shouldBe "And **** EUR, or a ****?"
        "And twenty-five hundred, or 2 hundred?".hidden() shouldBe "And ****, or ****?"
        TypedAmounts("Can I pay 1.2 million?", "EUR").hiddenIn("In 5 years, 1,200,000 is saved") shouldBe
            "In 5 years, **** is saved"
    }

    @Test
    fun `the larger of two in words is hidden where the answer repeats it`() {
        TypedAmounts("Can I spend between two and three thousand?", "EUR").hiddenIn("Yes, 3,000 leaves 5,000") shouldBe
            "Yes, **** leaves 5,000"
    }

    @Test
    fun `it can be in the phone's own digits`() {
        "Can I spend \u0665\u066C\u0660\u0660\u0660 a month, or \u0665\u0660 EGP?".hidden(currency = "EGP") shouldBe
            "Can I spend **** a month, or **** EGP?"
        // Kashmiri sets thousands apart with the Arabic comma
        "Can I spend 5\u060C000 a month?".hidden(currency = "INR") shouldBe "Can I spend **** a month?"
    }

    @Test
    fun `a small one is hidden with a currency beside it, a symbol or a code, before or after it`() {
        "Is \u20AC15 a day, 12.50 \u20AC or EUR 20 too much?".hidden() shouldBe
            "Is \u20AC**** a day, **** \u20AC or EUR **** too much?"
        "And 50 USD?".hidden() shouldBe "And **** USD?"
        // also before an answer has its currency
        "And 50 EUR?".hidden(currency = "") shouldBe "And **** EUR?"
        "Can I spend 50 euros more a week, or five dollars a day?".hidden() shouldBe
            "Can I spend **** euros more a week, or **** dollars a day?"
        // it's the amount's before it, not the count's after it
        "What if I skip my 5 EUR coffee, and 20 EUR 3 times?".hidden() shouldBe
            "What if I skip my **** EUR coffee, and **** EUR 3 times?"
    }

    @Test
    fun `a percent, a year, a date and a small number stay`() {
        listOf(
            "What if I spent 40% less, or 120 percent more?",
            "What did 2025 cost, and November 2026?",
            "What did I spend from 28.11.2026, in 3 months, on 2 cars and half a boat?",
            "What did I spend by 3:05 PM on one day of the five, or of 28 11 2026?",
        ).forEach { it.hidden() shouldBe it }
    }

    @Test
    fun `with the hints a percent is hidden whole, however it's written, and so are the months the balance lasts`() {
        // given: written to their tenth
        val typed = TypedAmounts("What if I spent 40% less?", "EUR", months = listOf(4.674))

        // then
        mapOf(
            "What if I spent 40% less, or 120 percent more?" to "What if I spent **** less, or **** more?",
            "Up 5 percentage points, to 41,2 % or twenty per cent" to "Up **** points, to **** or ****",
            "It lasts 4.7 months, or 4,7, for 5 cars in 2026" to "It lasts **** months, or ****, for 5 cars in 2026",
        ).forEach { (words, hidden) ->
            typed.hiddenIn(words, hints = true) shouldBe hidden
            typed.hiddenIn(words) shouldBe words
        }
    }

    @Test
    fun `a day and a count stay, also where the balance lasts as many months to the tenth`() {
        TypedAmounts("How long would it last?", "EUR", months = listOf(3.0))
            .hiddenIn("It lasts 3.0 months, since Nov 3, after 3 purchases", hints = true) shouldBe
            "It lasts **** months, since Nov 3, after 3 purchases"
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

    @Test
    fun `an answer's words keep the numbers a small typed amount is the same as`() {
        // given
        val typed = TypedAmounts("What if I skip my 2 EUR coffee, and one of 5 euros?", "EUR")

        // then
        "Car 2 lasts 5 months, half of 1 year, from May 5".let { typed.hiddenIn(it) shouldBe it }
        typed.hiddenIn("Skipping the 2 EUR one saves \u20AC5") shouldBe "Skipping the **** EUR one saves \u20AC****"
    }

    @Test
    fun `an amount the phone wrote is hidden whole, whichever language it's in`() {
        // given a typed amount that's the end of another
        val typed = TypedAmounts("Can I spend 500 more a month?", "EUR")

        inEveryLanguage { language ->
            listOf(500.0, 45_500.0, 1_234_500.0).forEach { amount ->
                // when
                val written = savedAmount(amount, "EUR").written
                val shown = typed.hiddenIn("It leaves $written a month").amountsHidden("EUR")

                // then
                withClue("$language: $written") { shown shouldBe "It leaves ****\u00A0EUR a month" }
            }
        }
    }

    @Test
    fun `an amount an answer's words repeat is hidden in whichever language's separators it's written`() {
        // given
        val question = "Can I spend 5000 a month, or 1234.50?"

        inEveryLanguage { language ->
            // when
            val written = TypedNumbers(listOf(question)).respelledIn("Yes, 5,000 or 1,234.5 leaves 7 months")

            // then
            withClue("$language: $written") {
                TypedAmounts(question, "EUR").hiddenIn(written) shouldBe "Yes, **** or **** leaves 7 months"
            }
        }
    }

    // On a phone in each language, the app in it too or in English.
    private fun inEveryLanguage(test: (String) -> Unit) = Locale.getAvailableLocales().forEach { language ->
        AppNumberFormat.phoneLanguage = { language }
        listOf(language, Locale.US).forEach { app ->
            Locale.setDefault(app)
            test("$language, the app in $app")
        }
    }

    private fun String.hidden(currency: String = "EUR") = TypedAmounts(this, currency).hiddenIn(this)
}
