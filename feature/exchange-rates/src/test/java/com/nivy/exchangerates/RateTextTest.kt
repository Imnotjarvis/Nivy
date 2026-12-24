package com.nivy.exchangerates

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.wallet.utils.AppNumberFormat
import com.nivy.wallet.utils.amountToDoubleOrNull
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

class RateTextTest {
    private val phoneLanguage = Locale.getDefault()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
        Locale.setDefault(phoneLanguage)
    }

    @Test
    fun `a downloaded rate has 5 significant digits`() {
        rateText(1.77214508, byHand = false) shouldBe "1.7721"
        rateText(0.93914521, byHand = false) shouldBe "0.93915"
        rateText(163.21470966, byHand = false) shouldBe "163.21"
        rateText(0.0000123456, byHand = false) shouldBe "0.000012346"
    }

    @Test
    fun `a downloaded rate has 2 decimals at least, and 12 at most`() {
        rateText(27318.44120035, byHand = false) shouldBe "27,318.44"
        rateText(1_234_567.0, byHand = false) shouldBe "1,234,567.00"
        rateText(1.0, byHand = false) shouldBe "1.00"
        rateText(1.95, byHand = false) shouldBe "1.95"
        rateText(0.00000000036412, byHand = false) shouldBe "0.000000000364"
    }

    @Test
    fun `a rate set by hand is as it was typed, with 2 decimals at least`() {
        rateText(1.95583, byHand = true) shouldBe "1.95583"
        rateText(1.1, byHand = true) shouldBe "1.10"
        rateText(27318.44120035, byHand = true) shouldBe "27,318.44120035"
        rateText(0.000000000001, byHand = true) shouldBe "0.000000000001"
    }

    @Test
    fun `a rate is in the phone's format`() {
        // given
        Locale.setDefault(Locale.GERMANY)

        // then
        rateText(27318.44120035, byHand = false) shouldBe "27.318,44"
        rateText(1.95583, byHand = true) shouldBe "1,95583"
    }

    @Test
    fun `a rate is in the format chosen, whatever the phone's language`() {
        // when: a comma on a phone in English
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA

        // then
        rateText(27318.44120035, byHand = false) shouldBe "27.318,44"
        rateText(1.95583, byHand = true) shouldBe "1,95583"

        // when: a point on phones in other languages
        AppNumberFormat.chosen = NumberDisplayFormat.POINT

        // then
        listOf("it-IT", "de-DE", "sv-SE", "ar-EG").forEach { language ->
            Locale.setDefault(Locale.forLanguageTag(language))
            rateText(27318.44120035, byHand = false) shouldBe "27,318.44"
            rateText(1.95583, byHand = true) shouldBe "1.95583"
        }
    }

    @Test
    fun `a rate set by hand reads back as it was, in every language and format`() {
        Locale.getAvailableLocales().forEach { language ->
            Locale.setDefault(language)
            NumberDisplayFormat.entries.forEach { format ->
                AppNumberFormat.chosen = format
                withClue("$format on a phone in $language") {
                    listOf(1.0853, 27318.44120035, 0.000000000001).forEach { rate ->
                        rateText(rate, byHand = true).amountToDoubleOrNull() shouldBe rate
                    }
                }
            }
        }
    }
}
