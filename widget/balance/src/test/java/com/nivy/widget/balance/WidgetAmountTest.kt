package com.nivy.widget.balance

import com.nivy.wallet.utils.AmountPrivacy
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
        AmountPrivacy.hidden = false
        Locale.setDefault(phoneLanguage)
    }

    @Test
    fun `the widget writes amounts as the app does, shortened from 100k on`() {
        widgetAmount(2_419.5, "EUR", hidden = false) shouldBe "2,419.50"
        widgetAmount(80.5, "EUR", hidden = false) shouldBe "80.50"
        widgetAmount(-1_234.0, "EUR", hidden = false) shouldBe "-1,234.00"
        widgetAmount(123_456.0, "EUR", hidden = false) shouldBe "123.46k"
    }

    @Test
    fun `the income and expenses are written in full with their code, as the balance is`() {
        widgetFigure(80.5, "EUR", hidden = false) shouldBe "80.50 EUR"
        widgetFigure(0.0, "EUR", hidden = false) shouldBe "0.00 EUR"
        widgetFigure(2_500.0, "EUR", hidden = false) shouldBe "2,500.00 EUR"
        widgetFigure(12_345.67, "EUR", hidden = false) shouldBe "12,345.67 EUR"
    }

    @Test
    fun `the balance, the income and the expenses keep one rule, in full under 100k and shortened from 100k on`() {
        widgetAmount(99_999.99, "EUR", hidden = false) shouldBe "99,999.99"
        widgetFigure(99_999.99, "EUR", hidden = false) shouldBe "99,999.99 EUR"
        widgetAmount(100_000.0, "EUR", hidden = false) shouldBe "100k"
        widgetFigure(100_000.0, "EUR", hidden = false) shouldBe "100k EUR"
        widgetFigure(123_456.0, "EUR", hidden = false) shouldBe "123.46k EUR"
    }

    @Test
    fun `a hidden amount shows Home's mask, whatever it is, and keeps its minus and its code`() {
        // The balance's code is drawn apart from its number, so it's not in the text.
        widgetAmount(2_419.5, "EUR", hidden = true) shouldBe "****"
        widgetAmount(-2_419.5, "EUR", hidden = true) shouldBe "-****"
        widgetAmount(-123_456.0, "EUR", hidden = true) shouldBe "-****"
        widgetAmount(-0.004, "EUR", hidden = true) shouldBe "****"
        widgetFigure(2_500.0, "EUR", hidden = true) shouldBe "**** EUR"
        widgetFigure(123_456.0, "EUR", hidden = true) shouldBe "**** EUR"
        widgetFigure(0.0, "EUR", hidden = true) shouldBe "**** EUR"
    }

    @Test
    fun `the widget goes by the setting it read, whatever the app's screens go by`() {
        listOf(false, true).forEach { onScreens ->
            // given: false is also what a process started for the widget alone has
            AmountPrivacy.hidden = onScreens

            // then
            widgetAmount(2_419.5, "EUR", hidden = true) shouldBe "****"
            widgetFigure(80.5, "EUR", hidden = true) shouldBe "**** EUR"
            widgetAmount(2_419.5, "EUR", hidden = false) shouldBe "2,419.50"
            widgetFigure(123_456.0, "EUR", hidden = false) shouldBe "123.46k EUR"
        }
    }
}
