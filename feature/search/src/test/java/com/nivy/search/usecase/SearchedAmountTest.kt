package com.nivy.search.usecase

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.AppNumberFormat
import com.nivy.wallet.utils.amountAndCode
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test
import java.util.Locale

class SearchedAmountTest {
    private val phoneLanguage = Locale.getDefault()

    @After
    fun restore() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
        AppNumberFormat.phoneLanguage = Locale::getDefault
        Locale.setDefault(phoneLanguage)
    }

    @Test
    fun `an amount is found by its digits, as far as they're typed`() {
        val amounts = listOf(2.4, 24.0, 24.05, 24.5, 24.59, 24.99, 25.0, 240.0, 1_024.5)

        "24".findsOf(amounts) shouldContainExactly listOf(24.0, 24.05, 24.5, 24.59, 24.99)
        "24.".findsOf(amounts) shouldContainExactly listOf(24.0, 24.05, 24.5, 24.59, 24.99)
        "24.5".findsOf(amounts) shouldContainExactly listOf(24.5, 24.59)
        "24.50".findsOf(amounts) shouldContainExactly listOf(24.5)
        "24.0".findsOf(amounts) shouldContainExactly listOf(24.0, 24.05)
    }

    @Test
    fun `every cent is found by itself alone, whatever a double makes of it`() {
        val cents = (1..200_000 step 7) + (100_000_000..100_001_000)

        cents.filterNot { cent ->
            val neighbors = listOf(cent - 1, cent, cent + 1).map { it / 100.0 }.filter { it > 0 }
            "%d.%02d".format(cent / 100, cent % 100).findsOf(neighbors) == listOf(cent / 100.0)
        } shouldBe emptyList()
    }

    @Test
    fun `an amount with more decimals than it shows is found as it shows`() {
        // Shown as 10.00, 25.00 and 0.00, and one that ends on half a cent, as a rate makes them, as 13.12.
        val amounts = listOf(9.996, 24.996, 0.004, 13.125)

        "10".findsOf(amounts) shouldContainExactly listOf(9.996)
        "9".findsOf(amounts) shouldContainExactly emptyList()
        "25.00".findsOf(amounts) shouldContainExactly listOf(24.996)
        "24.99".findsOf(amounts) shouldContainExactly emptyList()
        "0".findsOf(amounts) shouldContainExactly listOf(0.004)
        "13.12".findsOf(amounts) shouldContainExactly listOf(13.125)
        "13.13".findsOf(amounts) shouldContainExactly emptyList()
    }

    @Test
    fun `an amount is found as its row writes it, whatever the phone's language and the format chosen`() {
        val amounts = listOf(24.5, 1_800.75, 13.125, 1_234_567.89)

        val missed = Locale.getAvailableLocales().flatMap { locale ->
            Locale.setDefault(locale)
            NumberDisplayFormat.entries.flatMap { format ->
                AppNumberFormat.chosen = format
                amounts.map { amountAndCode(it, "EUR") to it }
                    .filterNot { (written, amount) -> SearchedAmount.from(written)?.isIn(value(amount)) == true }
                    .map { (written, _) -> "$format, $locale: $written" }
            }
        }

        missed shouldBe emptyList()
    }

    @Test
    fun `an amount is found as its row writes it, whatever the phone's language with the app in English`() {
        // given: as on a phone that lists English after its own language
        Locale.setDefault(Locale.US)

        val missed = Locale.getAvailableLocales().filterNot { language ->
            AppNumberFormat.phoneLanguage = { language }
            SearchedAmount.from(amountAndCode(1_234_567.89, "EUR"))?.isIn(value(1_234_567.89)) == true
        }

        missed shouldBe emptyList()
    }

    @Test
    fun `an amount is found by its digits whichever format is chosen, with a point or a comma`() {
        val amounts = listOf(24.0, 24.5, 24.59, 1_800.0, 1_800.5)
        val phones = listOf("en-US", "it-IT", "de-DE", "sv-SE", "ar-EG")

        phones.forEach { language ->
            Locale.setDefault(Locale.forLanguageTag(language))
            NumberDisplayFormat.entries.forEach { format ->
                AppNumberFormat.chosen = format
                withClue("$format on a phone in $language") {
                    listOf("24.5", "24,5").forEach { it.findsOf(amounts) shouldContainExactly listOf(24.5, 24.59) }
                    listOf("24.50", "24,50").forEach { it.findsOf(amounts) shouldContainExactly listOf(24.5) }
                    listOf("1800", "1,800", "1.800").forEach {
                        it.findsOf(amounts) shouldContainExactly listOf(1_800.0, 1_800.5)
                    }
                    listOf("1800.5", "1.800,5", "1,800.50").forEach {
                        it.findsOf(amounts) shouldContainExactly listOf(1_800.5)
                    }
                }
            }
        }
    }

    @Test
    fun `thousands and decimals are read however a country sets them apart`() {
        val amounts = listOf(1.8, 1_800.0, 1_800.5, 180_000.0, 1_800_500.0)

        listOf("1800", "1,800", "1.800", "1 800", "1'800", "1’800", "1\u00A0800", "1\u202F800").forEach {
            it.findsOf(amounts) shouldContainExactly listOf(1_800.0, 1_800.5)
        }
        listOf("1800.5", "1800,5", "1,800.50", "1.800,50", "1 800,50", "1’800.50").forEach {
            it.findsOf(amounts) shouldContainExactly listOf(1_800.5)
        }
        listOf("1800500", "1,800,500", "1.800.500", "1 800 500,00").forEach {
            it.findsOf(amounts) shouldContainExactly listOf(1_800_500.0)
        }
        listOf("180000", "180,000", "1,80,000.00").forEach {
            it.findsOf(amounts) shouldContainExactly listOf(180_000.0)
        }
        listOf("1,8", "1.80").forEach {
            it.findsOf(amounts) shouldContainExactly listOf(1.8)
        }
    }

    @Test
    fun `an amount is read as a row writes it, with its sign and its currency`() {
        val typed = listOf(
            "-24.50 EUR", "+24.50 EUR", "−24.50", "24.50eur", "24.50 E", " 24.50  eur ",
            "€24.50", "24.50 €", "-€ 24.50",
        )

        typed.filterNot { checkNotNull(SearchedAmount.from(it)).isIn(value(24.5)) } shouldBe emptyList()
    }

    @Test
    fun `with its currency's code, or the start of it, an amount is found in that one alone`() {
        val dollars = checkNotNull(SearchedAmount.from("24.50 USD"))
        dollars.isIn(value(24.5, "USD")) shouldBe true
        dollars.isIn(value(24.5, "EUR")) shouldBe false

        val either = checkNotNull(SearchedAmount.from("24.50"))
        either.isIn(value(24.5, "USD")) shouldBe true
        either.isIn(value(24.5, "EUR")) shouldBe true
    }

    @Test
    fun `a crypto's amount is found by all the decimals it shows`() {
        val bitcoin = listOf(0.5, 0.512345678, 1.80012, 1_800.0)

        "0.5".findsOf(bitcoin, "BTC") shouldContainExactly listOf(0.5, 0.512345678)
        "0.51234".findsOf(bitcoin, "BTC") shouldContainExactly listOf(0.512345678)
        "0.512345678".findsOf(bitcoin, "BTC") shouldContainExactly listOf(0.512345678)
        "0.512345679".findsOf(bitcoin, "BTC") shouldContainExactly emptyList()
        // Its thousands set apart, or its decimals.
        "1.800".findsOf(bitcoin, "BTC") shouldContainExactly listOf(1.80012, 1_800.0)
    }

    @Test
    fun `an amount is found by its digits also while the app hides its amounts`() {
        AmountPrivacy.hidden = true

        val found = try {
            "24.5".findsOf(listOf(24.0, 24.5, 24.59, 25.0))
        } finally {
            AmountPrivacy.hidden = false
        }

        found shouldContainExactly listOf(24.5, 24.59)
    }

    @Test
    fun `what isn't an amount isn't read as one`() {
        val typed = listOf(
            "", " ", "-", "€", "EUR", "coffee", "7-Eleven", "Car 2", "2 cars left", "#24", "007",
            "12.11.2026", "2026-11-12", "12:30", "24.5.1", "1,80,0", "1,800,50", "1.800 500", ".",
        )

        typed.filter { SearchedAmount.from(it) != null } shouldBe emptyList()
    }

    private fun String.findsOf(amounts: List<Double>, currency: String = "EUR"): List<Double> {
        val typed = checkNotNull(SearchedAmount.from(this)) { "\"$this\" isn't read as an amount" }
        return amounts.filter { typed.isIn(value(it, currency)) }
    }

    private fun value(amount: Double, currency: String = "EUR") =
        PositiveValue(PositiveDouble.unsafe(amount), AssetCode.unsafe(currency))
}
