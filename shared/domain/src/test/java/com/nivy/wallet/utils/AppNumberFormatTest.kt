package com.nivy.wallet.utils

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.NumberDisplayFormat.COMMA
import com.nivy.base.model.NumberDisplayFormat.PHONE
import com.nivy.base.model.NumberDisplayFormat.POINT
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.After
import org.junit.Test
import java.math.BigDecimal
import java.util.Locale
import kotlin.math.pow
import kotlin.random.Random

/** The number format chosen in the settings, on phones whose language writes numbers another way. */
class AppNumberFormatTest {
    private val defaultLocale = Locale.getDefault()
    private val defaultPhoneLanguage = AppNumberFormat.phoneLanguage

    @After
    fun tearDown() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
        AppNumberFormat.phoneLanguage = defaultPhoneLanguage
        Locale.setDefault(defaultLocale)
    }

    @Test
    fun `every formatter writes a decimal comma once it's chosen, on a phone in English`() {
        // given
        phone("en-US", COMMA)

        // then
        writtenByEveryFormatter() shouldBe mapOf(
            "amount" to "1.234,50",
            "amount below zero" to "-1.234.567,89",
            "too small to show" to "0,00",
            "crypto" to "1.234,000000001",
            "with its code" to "-1.234,50 EUR",
            "kept on a line" to "1.234,50\u00A0EUR",
            "thousands" to "123,46k",
            "millions" to "-1,25m",
            "whole millions" to "2m",
            "nothing to shorten" to "999,5",
            "decimals" to "1234,6",
            "grouped" to "1.234,57",
            "gain" to "+6,2%",
            "count" to "1.234.567",
        )
        localDecimalSeparator() shouldBe ","
    }

    @Test
    fun `every formatter writes a decimal point once it's chosen, on a phone in another language`() {
        for (language in listOf("it-IT", "de-DE", "ar-EG")) {
            // given
            phone(language, POINT)

            // then
            withClue(language) {
                writtenByEveryFormatter() shouldBe mapOf(
                    "amount" to "1,234.50",
                    "amount below zero" to "-1,234,567.89",
                    "too small to show" to "0.00",
                    "crypto" to "1,234.000000001",
                    "with its code" to "-1,234.50 EUR",
                    "kept on a line" to "1,234.50\u00A0EUR",
                    "thousands" to "123.46k",
                    "millions" to "-1.25m",
                    "whole millions" to "2m",
                    "nothing to shorten" to "999.5",
                    "decimals" to "1234.6",
                    "grouped" to "1,234.57",
                    "gain" to "+6.2%",
                    "count" to "1,234,567",
                )
                localDecimalSeparator() shouldBe "."
            }
        }
    }

    @Test
    fun `a widget's format is the one it's given, whichever the app has`() {
        // given
        phone("en-US", COMMA)

        // then
        1_234.5.formatAlways("EUR", POINT) shouldBe "1,234.50"
        listOf(999.5, 1_250.0, 123_456.0, 1_250_000.0).map { shortenAlways(it, POINT) } shouldBe
            listOf("999.5", "1.25k", "123.46k", "1.25m")
        numberFormat("0.0", POINT).format(1.5) shouldBe "1.5"
    }

    @Test
    fun `an amount typed digit by digit is written in the format chosen at each key, and read back whole`() {
        // given
        val typed = mapOf(
            COMMA to listOf("1", "12", "123", "1.234", "12.345", "123.456", "1.234.567", "1.234.567,", "1.234.567,8"),
            POINT to listOf("1", "12", "123", "1,234", "12,345", "123,456", "1,234,567", "1,234,567.", "1,234,567.8"),
        )

        for ((language, format) in OtherThanThePhones) {
            phone(language, format)
            withClue("$format on a phone in $language") {
                // when
                val texts = typing("1234567" + localDecimalSeparator() + "8")

                // then
                texts shouldBe typed.getValue(format)
                texts.last().amountToDoubleOrNull() shouldBe 1_234_567.8
                // A third decimal isn't taken, but in crypto.
                formatInputAmount("EUR", texts.last() + "9", newSymbol = "1") shouldBe null
                formatInputAmount("BTC", texts.last() + "9", newSymbol = "1")?.amountToDoubleOrNull() shouldBe
                    1_234_567.891
            }
        }
    }

    @Test
    fun `an amount taken back digit by digit reads as what's left of it`() {
        for ((language, format) in OtherThanThePhones) {
            phone(language, format)
            withClue("$format on a phone in $language") {
                // when: the last sign goes at each step, and the rest is written again
                val left = generateSequence((-1_234.56).formatAlways("EUR")) { text ->
                    formatInputAmount("EUR", text.dropLast(1), newSymbol = "")
                }

                // then
                left.map { it.amountToDoubleOrNull() }.toList() shouldBe
                    listOf(-1_234.56, -1_234.5, -1_234.0, -1_234.0, -123.0, -12.0, -1.0)
            }
        }
    }

    @Test
    fun `an amount reads back as it was in each format, in every language`() {
        for (language in Locale.getAvailableLocales()) {
            Locale.setDefault(language)
            for (format in NumberDisplayFormat.entries) {
                AppNumberFormat.chosen = format
                everyAmountReadsBack("$format on a phone in $language")
            }
        }
    }

    @Test
    fun `an amount reads back as it was on a phone in any language whose app is in English`() {
        // given
        Locale.setDefault(Locale.US)

        for (language in Locale.getAvailableLocales()) {
            AppNumberFormat.phoneLanguage = { language }
            everyAmountReadsBack("The phone in $language, the app in English")
            withClue(language) { 1_234.5.formatAlways("EUR").filter { it.isDigit() } shouldBe "123450" }
        }
    }

    @Test
    fun `like the phone goes by the phone's first language, not by the one the app is in`() {
        // given: a phone in Italian that lists English too, which Android then gives the app
        Locale.setDefault(Locale.US)
        AppNumberFormat.phoneLanguage = { Locale.ITALY }

        // then
        AppNumberFormat.chosen shouldBe PHONE
        1_234.56.format("EUR") shouldBe "1.234,56"
        0.5.formatDecimals(1) shouldBe "0,5"
        "1.234,56".amountToDoubleOrNull() shouldBe 1_234.56

        // when: the phone's language changes while the app is open
        AppNumberFormat.phoneLanguage = { Locale.US }

        // then
        1_234.56.format("EUR") shouldBe "1,234.56"
    }

    @Test
    fun `an Egyptian phone has 0-9 where the app is in English, and its own digits where nothing is`() {
        // given
        val egyptian = Locale.forLanguageTag("ar-EG")
        AppNumberFormat.phoneLanguage = { egyptian }

        // when: it lists English too
        Locale.setDefault(Locale.US)

        // then
        1_234.56.format("EUR") shouldBe "1,234.56"
        formatInt(12_345) shouldBe "12,345"

        // when: it's in Arabic alone
        Locale.setDefault(egyptian)

        // then
        1_234.56.format("EUR") shouldBe "١٬٢٣٤٫٥٦"
        formatInt(12_345) shouldBe "١٢٬٣٤٥"
        0.25.formatDecimals(1) shouldBe "٠٫٣"
        shortenAlways(100_000.0) shouldBe "١٠٠k"
    }

    @Test
    fun `decimals are rounded as they always were, half up from the digits a number reads as`() {
        // given
        Locale.setDefault(Locale.US)
        val random = Random(seed = 20_261_224)
        val anySize = List(20_000) { random.nextDouble(-1.0, 1.0) * 10.0.pow(random.nextInt(-3, 13)) }
        // Numbers of few decimals, most of which end in the 5 that a rounding turns on.
        val halves = List(20_000) { "${random.nextInt(-99_999, 99_999)}5E-${random.nextInt(1, 6)}".toDouble() }

        for (number in anySize + halves + listOf(0.0, 0.125, 1.005, 2.5, -2.5, 1.0E17, Double.MIN_VALUE)) {
            for (decimals in listOf(0, 1, 2, 4, 9)) {
                withClue("$number to $decimals decimals") {
                    number.formatDecimals(decimals) shouldBe
                        String.format(Locale.US, "%.${decimals}f", number).withoutMinusZero()
                    number.formatGrouped(decimals) shouldBe
                        String.format(Locale.US, "%,.${decimals}f", number).withoutMinusZero()
                }
            }
        }
    }

    @Test
    fun `what rounds to zero has no minus`() {
        Locale.setDefault(Locale.US)

        (-0.04).formatDecimals(1) shouldBe "0.0"
        (-0.0).formatDecimals(0) shouldBe "0"
        (-0.004).formatGrouped(2) shouldBe "0.00"
        shortenAlways(-0.0) shouldBe "0"
    }

    @Test
    fun `an amount with nothing to shorten keeps its decimals, without the noise past the ninth`() {
        Locale.setDefault(Locale.US)

        listOf(999.5, -12.34, 5.0, 0.1 + 0.2, 0.000000001).map { shortenAlways(it) } shouldBe
            listOf("999.5", "-12.34", "5", "0.3", "0.000000001")
    }

    @Test
    fun `what isn't a number is written without failing`() {
        for ((language, format) in OtherThanThePhones + ("ar-EG" to PHONE)) {
            phone(language, format)
            for (number in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
                withClue("$number, $format on a phone in $language") {
                    number.formatDecimals(2) shouldNotBe ""
                    number.formatGrouped(2) shouldNotBe ""
                    number.formatAlways("EUR") shouldNotBe ""
                    shortenAlways(number) shouldNotBe ""
                }
            }
        }
    }

    private fun phone(language: String, format: NumberDisplayFormat) {
        Locale.setDefault(Locale.forLanguageTag(language))
        AppNumberFormat.chosen = format
    }

    private fun writtenByEveryFormatter(): Map<String, String> = mapOf(
        "amount" to 1_234.5.format("EUR"),
        "amount below zero" to (-1_234_567.89).formatAlways("EUR"),
        "too small to show" to (-0.004).format("EUR"),
        "crypto" to 1_234.000000001.format("BTC"),
        "with its code" to amountAndCode(-1_234.5, "EUR"),
        "kept on a line" to keptAmount(1_234.5, "EUR"),
        "thousands" to shortenAmount(123_456.0),
        "millions" to shortenAmount(-1_250_000.0),
        "whole millions" to shortenAmount(2_000_000.0),
        "nothing to shorten" to shortenAmount(999.5),
        "decimals" to 1_234.56.formatDecimals(1),
        "grouped" to 1_234.565.formatGrouped(2),
        "gain" to formatGainPercent(gain = 62.0, invested = 1_000.0).orEmpty(),
        "count" to formatInt(1_234_567),
    )

    // What the number keys have written after each of [keys].
    private fun typing(keys: String): List<String> = keys
        .runningFold("") { text, key -> formatInputAmount("EUR", text, newSymbol = key.toString()) ?: text }
        .drop(1)

    private fun everyAmountReadsBack(where: String) {
        for ((currency, amounts) in AmountsToKeep) {
            for (amount in amounts + amounts.map { -it }) {
                val text = amount.formatAlways(currency)
                withClue("$amount $currency, written $text. $where") {
                    text.amountToDoubleOrNull() shouldBe amount
                    // As the keys write it, with nothing more typed.
                    formatInputAmount(currency, text, newSymbol = "")?.amountToDoubleOrNull() shouldBe amount
                }
            }
        }
    }
}

/** Phones with the format their language doesn't have: a comma on one in English, a point on the others. */
private val OtherThanThePhones =
    listOf("en-US" to COMMA, "it-IT" to POINT, "de-DE" to POINT, "ar-EG" to POINT)

// Amounts of two decimals, and of crypto's nine.
private val AmountsToKeep = mapOf(
    "EUR" to listOf(0.01, 0.55, 12.5, 999.99, 1_234.56, 1_234_567.89, 9_876_543_210.12),
    "BTC" to listOf(0.000000001, 0.123456789, 1_234.000000001, 1_234_567.123456789),
)

private fun String.withoutMinusZero(): String =
    if (BigDecimal(replace(",", "")).signum() == 0) removePrefix("-") else this
