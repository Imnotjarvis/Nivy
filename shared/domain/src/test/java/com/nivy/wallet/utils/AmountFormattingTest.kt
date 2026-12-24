package com.nivy.wallet.utils

import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

class AmountFormattingTest {
    private val defaultLocale = Locale.getDefault()

    @Before
    fun arabicLocale() {
        // Formats numbers with Arabic-Indic digits (١٢٣), as an Arabic Android device does.
        Locale.setDefault(Locale.forLanguageTag("ar-EG"))
    }

    @After
    fun restoreLocale() {
        Locale.setDefault(defaultLocale)
    }

    @Test
    fun `amounts typed digit by digit keep every digit`() {
        val typed = listOf("1", "2", "3").fold("") { amount, key ->
            formatInputAmount(currency = "USD", amount = amount, newSymbol = key) ?: amount
        }

        typed.amountToDoubleOrNull() shouldBe 123.0
    }

    @Test
    fun `amounts past the Int range keep their value`() {
        val typed = "3000000000".map { it.toString() }.fold("") { amount, key ->
            formatInputAmount(currency = "VND", amount = amount, newSymbol = key) ?: amount
        }

        typed.amountToDoubleOrNull() shouldBe 3_000_000_000.0
    }

    @Test
    fun `a calculator expression with localized digits evaluates`() {
        "${formatInt(12)}+3".normalizeExpression() shouldBe "12+3"
    }

    @Test
    fun `an amount reads back as it was in every language, whatever its digits and its minus`() {
        Locale.getAvailableLocales().forEach { locale ->
            Locale.setDefault(locale)
            listOf(1_234.5, -1_234.5, -0.5).forEach { amount ->
                val text = amount.format("EUR")
                withClue("$text in $locale") { text.amountToDoubleOrNull() shouldBe amount }
            }
        }
    }

    @Test
    fun `an amount under zero keeps its minus as it's typed and as it's cut, in every language`() {
        Locale.getAvailableLocales().forEach { locale ->
            Locale.setDefault(locale)
            val typed = (-0.55).format("EUR").dropLast(1)
            withClue("$typed, then 7, or cut, in $locale") {
                formatInputAmount("EUR", typed, newSymbol = "7")?.amountToDoubleOrNull() shouldBe -0.57
                formatInputAmount("EUR", typed, newSymbol = "")?.amountToDoubleOrNull() shouldBe -0.5
            }
        }
    }

    @Test
    fun `an amount too small to show is zero, without a minus`() {
        Locale.setDefault(Locale.US)

        // What's left of 0.30 after 0.10 and 0.20, as the numbers that hold them have it.
        (0.3 - (0.1 + 0.2)).format("EUR") shouldBe "0.00"
        (-0.004).format("EUR") shouldBe "0.00"
        (-0.006).format("EUR") shouldBe "-0.01"
        (-0.0000000004).format("BTC") shouldBe "0"
        (-0.0000000006).format("BTC") shouldBe "-0.000000001"
    }

    @Test
    fun `an amount of crypto shows the decimals it has, up to nine`() {
        Locale.setDefault(Locale.US)

        listOf(0.0, 1.0, 100.0, 1_234.5, 0.000000001, 0.1234567891).map { it.format("BTC") } shouldBe
            listOf("0", "1", "100", "1,234.5", "0.000000001", "0.123456789")
    }

    @Test
    fun `a shortened amount is in millions from where thousands would round to a thousand`() {
        Locale.setDefault(Locale.US)

        listOf(100_000.0, 125_500.0, 999_994.0, 999_995.0, 999_999.99, 1_000_000.0, 1_250_000.0, 1_999_999.0)
            .map(::shortenAmount) shouldBe listOf("100k", "125.50k", "999.99k", "1m", "1m", "1m", "1.25m", "2m")
        shortenAmount(-999_999.0) shouldBe "-1m"
    }

    @Test
    fun `a cost has 2 decimals from ten cents on, 3 below, and is never on two lines`() {
        Locale.setDefault(Locale.US)

        mapOf(
            0.0 to "0.00",
            0.0000001 to "under 0.001",
            0.00099 to "under 0.001",
            0.001 to "0.001",
            0.0028 to "0.003",
            0.0994 to "0.099",
            // To 3 decimals it would be 0.100.
            0.0996 to "0.10",
            0.1 to "0.10",
            0.1234 to "0.12",
            1.5 to "1.50",
            1_234.5 to "1,234.50",
        ).forEach { (dollars, written) ->
            withClue(dollars) { costInDollars(dollars) shouldBe "$written USD".replace(' ', '\u00A0') }
        }
    }
}
