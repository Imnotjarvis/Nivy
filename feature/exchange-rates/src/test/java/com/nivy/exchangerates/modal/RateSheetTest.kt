package com.nivy.exchangerates.modal

import com.nivy.exchangerates.RatesEvent
import com.nivy.exchangerates.data.RateUi
import com.nivy.exchangerates.data.SavedRate
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** What Enter saves in a rate's sheet. */
class RateSheetTest {
    private val phoneLanguage = Locale.getDefault()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(phoneLanguage)
    }

    @Test
    fun `a currency with no rate yet gets the one typed`() {
        sheet(saved = null).save(1.08) shouldBe RatesEvent.AddRate(RateUi("EUR", "USD", 1.08))
    }

    @Test
    fun `a rate becomes the one typed, whether it was downloaded or set by hand`() {
        val rate = RateUi("EUR", "USD", 1.08123456)

        sheet(SavedRate(rate, byHand = false)).save(1.1) shouldBe RatesEvent.UpdateRate(rate, newRate = 1.1)
        sheet(SavedRate(rate, byHand = true)).save(1.1) shouldBe RatesEvent.UpdateRate(rate, newRate = 1.1)
    }

    @Test
    fun `a downloaded rate entered as the sheet opened is kept whole, not as short as it's written`() {
        // given: written "1.0812"
        val rate = RateUi("EUR", "USD", 1.08123456)

        // when
        val saved = sheet(SavedRate(rate, byHand = false)).save(1.0812)

        // then
        saved shouldBe RatesEvent.UpdateRate(rate, newRate = 1.08123456)
    }

    @Test
    fun `so is one written with the separators of another language`() {
        // given: written "27.318,44"
        Locale.setDefault(Locale.GERMANY)
        val rate = RateUi("EUR", "USD", 27318.44120035)

        // when
        val saved = sheet(SavedRate(rate, byHand = false)).save(27318.44)

        // then
        saved shouldBe RatesEvent.UpdateRate(rate, newRate = 27318.44120035)
    }

    @Test
    fun `a rate set by hand is changed to a shorter one, as it's written whole`() {
        val rate = RateUi("EUR", "USD", 1.08123456)

        val saved = sheet(SavedRate(rate, byHand = true)).save(1.0812)

        saved shouldBe RatesEvent.UpdateRate(rate, newRate = 1.0812)
    }

    private fun sheet(saved: SavedRate?) =
        RateSheetData(baseCurrency = "EUR", currency = "USD", name = "US Dollar", saved = saved)
}
