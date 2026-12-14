package com.nivy.widget.balance

import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

class WidgetAmountTest {
    private val phoneLanguage = Locale.getDefault()

    @Before
    fun english() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun restore() {
        Locale.setDefault(phoneLanguage)
    }

    @Test
    fun `the widget writes amounts as the app does, shortened from 100k on`() {
        widgetAmount(2_419.5, "EUR") shouldBe "2,419.50"
        widgetAmount(80.5, "EUR") shouldBe "80.50"
        widgetAmount(-1_234.0, "EUR") shouldBe "-1,234.00"
        widgetAmount(123_456.0, "EUR") shouldBe "123.46k"
    }

    @Test
    fun `the income and expenses are written in full with their code, as the balance is`() {
        widgetFigure(80.5, "EUR") shouldBe "80.50 EUR"
        widgetFigure(0.0, "EUR") shouldBe "0.00 EUR"
        widgetFigure(2_500.0, "EUR") shouldBe "2,500.00 EUR"
        widgetFigure(12_345.67, "EUR") shouldBe "12,345.67 EUR"
    }

    @Test
    fun `the balance, the income and the expenses keep one rule, in full under 100k and shortened from 100k on`() {
        widgetBalance(99_999.99, "EUR", hidden = false) shouldBe "99,999.99"
        widgetFigure(99_999.99, "EUR") shouldBe "99,999.99 EUR"
        widgetBalance(100_000.0, "EUR", hidden = false) shouldBe "100k"
        widgetFigure(100_000.0, "EUR") shouldBe "100k EUR"
        widgetFigure(123_456.0, "EUR") shouldBe "123.46k EUR"
    }

    @Test
    fun `a hidden balance or income shows Home's mask, and the balance's code stays beside it`() {
        // The code is drawn apart from the balance's number, so only the number is masked.
        widgetBalance(2_419.5, "EUR", hidden = true) shouldBe "****"
        // Home's cards write a hidden income without its code.
        widgetFigure(2_500.0, "EUR", hidden = true) shouldBe "****"
    }
}
