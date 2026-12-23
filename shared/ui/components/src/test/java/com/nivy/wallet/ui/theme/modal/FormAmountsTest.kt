package com.nivy.wallet.ui.theme.modal

import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** Which amounts a form hides while the app hides its own: the one it was opened with, until it's changed. */
class FormAmountsTest {
    private val locale = Locale.getDefault()

    @Before
    fun hideAmounts() {
        Locale.setDefault(Locale.US)
        AmountPrivacy.hidden = true
    }

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        Locale.setDefault(locale)
    }

    @Test
    fun `the amount a form was opened with is hidden, and one typed in it shows`() {
        formAmountAndCode(1_500.0, saved = 1_500.0, currency = "EUR") shouldBe "**** EUR"
        formAmountAndCode(-1_500.0, saved = -1_500.0, currency = "EUR") shouldBe "-**** EUR"
        formAmountAndCode(1_500.01, saved = 1_500.0, currency = "EUR") shouldBe "1,500.01 EUR"
        formAmountAndCode(1_500.0, saved = -1_500.0, currency = "EUR") shouldBe "1,500.00 EUR"
    }

    @Test
    fun `an amount typed in a new form shows, and so does 0, as a field left empty`() {
        hiddenInForm(20.0, saved = null, currency = "EUR") shouldBe false
        hiddenInForm(20.0, saved = 0.0, currency = "EUR") shouldBe false
        hiddenInForm(0.0, saved = 0.0, currency = "EUR") shouldBe false
        formAmountAndCode(0.0, saved = 0.0, currency = "EUR") shouldBe "0.00 EUR"
    }

    @Test
    fun `an amount the keypad gives back as it opened, without the decimals it doesn't show, stays hidden`() {
        // A balance as the database adds it up, and one converted at a rate.
        hiddenInForm(0.3, saved = 0.1 + 0.2, currency = "EUR") shouldBe true
        hiddenInForm(1_234.57, saved = 1_234.5678, currency = "EUR") shouldBe true
        // Crypto shows more of them.
        hiddenInForm(0.123, saved = 0.1234, currency = "BTC") shouldBe false
    }

    @Test
    fun `while the app shows its amounts, a form shows them all`() {
        AmountPrivacy.hidden = false

        formAmountAndCode(1_500.0, saved = 1_500.0, currency = "EUR") shouldBe "1,500.00 EUR"
        hiddenInForm(1_500.0, saved = 1_500.0, currency = "EUR") shouldBe false
    }
}
