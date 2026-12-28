package com.nivy.widget.balance

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.NumberDisplayFormat.COMMA
import com.nivy.base.model.NumberDisplayFormat.PHONE
import com.nivy.base.model.NumberDisplayFormat.POINT
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

class WidgetAmountTest {
    private val defaultLocale = Locale.getDefault()
    private val defaultPhoneLanguage = AppNumberFormat.phoneLanguage

    @Before
    fun english() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun restore() {
        AmountPrivacy.hidden = false
        AppNumberFormat.chosen = NumberDisplayFormat.Default
        AppNumberFormat.phoneLanguage = defaultPhoneLanguage
        Locale.setDefault(defaultLocale)
    }

    @Test
    fun `the widget writes amounts as the app does, shortened from 100k on`() {
        widgetAmount(2_419.5, "EUR", hidden = false, format = PHONE) shouldBe "2,419.50"
        widgetAmount(80.5, "EUR", hidden = false, format = PHONE) shouldBe "80.50"
        widgetAmount(-1_234.0, "EUR", hidden = false, format = PHONE) shouldBe "-1,234.00"
        widgetAmount(123_456.0, "EUR", hidden = false, format = PHONE) shouldBe "123.46k"
    }

    @Test
    fun `the income and expenses are written in full with their code, as the balance is`() {
        withCode(80.5, "EUR", hidden = false, format = PHONE) shouldBe "80.50 EUR"
        withCode(0.0, "EUR", hidden = false, format = PHONE) shouldBe "0.00 EUR"
        withCode(2_500.0, "EUR", hidden = false, format = PHONE) shouldBe "2,500.00 EUR"
        withCode(12_345.67, "EUR", hidden = false, format = PHONE) shouldBe "12,345.67 EUR"
    }

    @Test
    fun `the balance, the income and the expenses keep one rule, in full under 100k and shortened from 100k on`() {
        widgetAmount(99_999.99, "EUR", hidden = false, format = PHONE) shouldBe "99,999.99"
        withCode(99_999.99, "EUR", hidden = false, format = PHONE) shouldBe "99,999.99 EUR"
        widgetAmount(100_000.0, "EUR", hidden = false, format = PHONE) shouldBe "100k"
        withCode(100_000.0, "EUR", hidden = false, format = PHONE) shouldBe "100k EUR"
        withCode(123_456.0, "EUR", hidden = false, format = PHONE) shouldBe "123.46k EUR"
    }

    @Test
    fun `a hidden amount shows Home's mask, whatever it is, and keeps its minus and its code`() {
        widgetAmount(2_419.5, "EUR", hidden = true, format = PHONE) shouldBe "****"
        widgetAmount(-2_419.5, "EUR", hidden = true, format = PHONE) shouldBe "-****"
        widgetAmount(-123_456.0, "EUR", hidden = true, format = PHONE) shouldBe "-****"
        widgetAmount(-0.004, "EUR", hidden = true, format = PHONE) shouldBe "****"
        withCode(2_500.0, "EUR", hidden = true, format = PHONE) shouldBe "**** EUR"
        withCode(123_456.0, "EUR", hidden = true, format = PHONE) shouldBe "**** EUR"
        withCode(0.0, "EUR", hidden = true, format = PHONE) shouldBe "**** EUR"
    }

    @Test
    fun `the widget goes by the setting it read, whatever the app's screens go by`() {
        listOf(false, true).forEach { onScreens ->
            // given: false is also what a process started for the widget alone has
            AmountPrivacy.hidden = onScreens

            // then
            widgetAmount(2_419.5, "EUR", hidden = true, format = PHONE) shouldBe "****"
            withCode(80.5, "EUR", hidden = true, format = PHONE) shouldBe "**** EUR"
            widgetAmount(2_419.5, "EUR", hidden = false, format = PHONE) shouldBe "2,419.50"
            withCode(123_456.0, "EUR", hidden = false, format = PHONE) shouldBe "123.46k EUR"
        }
    }

    @Test
    fun `the widget writes amounts with a decimal comma once it's chosen, shortened ones too`() {
        widgetAmount(2_419.5, "EUR", hidden = false, format = COMMA) shouldBe "2.419,50"
        widgetAmount(-1_234.0, "EUR", hidden = false, format = COMMA) shouldBe "-1.234,00"
        widgetAmount(99_999.99, "EUR", hidden = false, format = COMMA) shouldBe "99.999,99"
        widgetAmount(100_000.0, "EUR", hidden = false, format = COMMA) shouldBe "100k"
        widgetAmount(-123_456.0, "EUR", hidden = false, format = COMMA) shouldBe "-123,46k"
        widgetAmount(1_250_000.0, "EUR", hidden = false, format = COMMA) shouldBe "1,25m"
        withCode(80.5, "EUR", hidden = false, format = COMMA) shouldBe "80,50 EUR"
        withCode(123_456.0, "EUR", hidden = false, format = COMMA) shouldBe "123,46k EUR"
    }

    @Test
    fun `the widget writes amounts with a decimal point once it's chosen, on a phone that writes a comma`() {
        // given
        Locale.setDefault(Locale.ITALY)

        // then
        widgetAmount(2_419.5, "EUR", hidden = false, format = POINT) shouldBe "2,419.50"
        widgetAmount(-123_456.0, "EUR", hidden = false, format = POINT) shouldBe "-123.46k"
        withCode(80.5, "EUR", hidden = false, format = POINT) shouldBe "80.50 EUR"
    }

    @Test
    fun `like the phone, the widget writes amounts as the phone's first language does, not as English`() {
        // given: a phone in Italian that lists English too, which Android then gives the app
        AppNumberFormat.phoneLanguage = { Locale.ITALY }

        // then
        widgetAmount(2_419.5, "EUR", hidden = false, format = PHONE) shouldBe "2.419,50"
        withCode(123_456.0, "EUR", hidden = false, format = PHONE) shouldBe "123,46k EUR"
    }

    @Test
    fun `crypto keeps its decimals in each format`() {
        widgetAmount(1_234.056789, "BTC", hidden = false, format = PHONE) shouldBe "1,234.056789"
        widgetAmount(1_234.056789, "BTC", hidden = false, format = COMMA) shouldBe "1.234,056789"
        withCode(0.000000001, "BTC", hidden = false, format = COMMA) shouldBe "0,000000001 BTC"
        withCode(0.000000001, "BTC", hidden = false, format = POINT) shouldBe "0.000000001 BTC"
    }

    @Test
    fun `a hidden amount is masked the same in each format`() {
        NumberDisplayFormat.entries.forEach { format ->
            withClue(format) {
                widgetAmount(-2_419.5, "EUR", hidden = true, format = format) shouldBe "-****"
                withCode(123_456.0, "EUR", hidden = true, format = format) shouldBe "**** EUR"
            }
        }
    }

    @Test
    fun `the widget writes amounts in the format it read, whatever the app's screens are in`() {
        NumberDisplayFormat.entries.forEach { onScreens ->
            withClue("on the app's screens: $onScreens") {
                // given: the default is also what a process started for the widget alone has
                AppNumberFormat.chosen = onScreens

                // then
                widgetAmount(2_419.5, "EUR", hidden = false, format = COMMA) shouldBe "2.419,50"
                withCode(123_456.0, "EUR", hidden = false, format = COMMA) shouldBe "123,46k EUR"
                widgetAmount(2_419.5, "EUR", hidden = false, format = POINT) shouldBe "2,419.50"
                withCode(123_456.0, "EUR", hidden = false, format = POINT) shouldBe "123.46k EUR"
                widgetAmount(2_419.5, "EUR", hidden = false, format = PHONE) shouldBe "2,419.50"
            }
        }
    }

    // As the widget writes one with its code, on a line.
    private fun withCode(amount: Double, currency: String, hidden: Boolean, format: NumberDisplayFormat): String =
        WidgetMoney(widgetAmount(amount, currency, hidden, format), currency).whole
}
