package com.nivy.exchangerates

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.exchangerates.data.RateUi
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test
import java.util.Locale

/**
 * What the page's sheets send: a rate changed, entered as it opened or given back to the market, and
 * one added for a currency that was searched for.
 */
class RateSheetsTapTest : PageTapTest() {
    private val sent = mutableListOf<RatesEvent>()

    @After
    fun writeNumbersAsThePhone() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    @Test
    fun `a rate set by hand can go back to the market rate, which closes its sheet`() {
        // when
        onThePage(tap("USD"), tap(Reset))

        // then
        sent shouldBe listOf(RatesEvent.RemoveOverride(RateUi("EUR", "USD", 1.09)))
        words shouldNotContain Reset
        words shouldNotContain Enter
    }

    @Test
    fun `a downloaded rate has no market rate to go back to, and entered as it opened it's kept whole`() {
        // when
        onThePage(tap("GBP"))
        val open = words
        onThePage(tap("GBP"), tap(Enter))

        // then
        open shouldContain "British Pound"
        open shouldContain Enter
        open shouldNotContain Reset
        sent shouldBe listOf(RatesEvent.UpdateRate(Pound, newRate = 0.84123775))
        words shouldNotContain Enter
    }

    @Test
    fun `a rate typed over a downloaded one takes its place`() {
        // when
        onThePage(tap("GBP"), tap("2"), tap("."), tap("5"), tap(Enter))

        // then
        sent shouldBe listOf(RatesEvent.UpdateRate(Pound, newRate = 2.5))
    }

    @Test
    fun `a sum goes on from a downloaded rate as it reads, and is set by hand as it's written`() {
        // when
        onThePage(tap("GBP"), tap("×"), tap("2"))
        val sum = words
        onThePage(tap("GBP"), tap("×"), tap("2"), tap(Enter))

        // then
        sum shouldContainAll listOf("0.84124×2", "= 1.68248 GBP")
        sent shouldBe listOf(RatesEvent.UpdateRate(Pound, newRate = 1.68248))
    }

    @Test
    fun `with a decimal comma chosen on a phone in English, a rate is kept, summed and typed as it reads`() {
        // given
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA

        // when
        onThePage(tap("GBP"), tap(Enter))
        onThePage(tap("GBP"), tap("×"), tap("2"))
        val sum = words
        onThePage(tap("GBP"), tap("×"), tap("2"), tap(Enter))
        onThePage(tap("GBP"), *keys("1234,5678"))
        val typed = words
        onThePage(tap("GBP"), *keys("1234,5678"), tap(Enter))

        // then
        sum shouldContainAll listOf("0,84124×2", "= 1,68248 GBP")
        typed shouldContain "1.234,5678 GBP"
        sent.map { (it as RatesEvent.UpdateRate).newRate } shouldBe listOf(0.84123775, 1.68248, 1_234.5678)
    }

    @Test
    fun `with a decimal point chosen on a phone in Italian, a rate is kept, summed and typed as it reads`() {
        // given
        Locale.setDefault(Locale.ITALY)
        AppNumberFormat.chosen = NumberDisplayFormat.POINT

        // when
        onThePage(tap("GBP"), tap(Enter))
        onThePage(tap("GBP"), tap("×"), tap("2"), tap(Enter))
        onThePage(tap("GBP"), *keys("1234.5678"), tap(Enter))

        // then
        sent.map { (it as RatesEvent.UpdateRate).newRate } shouldBe listOf(0.84123775, 1.68248, 1_234.5678)
    }

    @Test
    fun `a rate is added for a currency found by its name`() {
        // when
        onThePage(tap(AddRate), type("georgian", field = SheetSearch), tap("GEL"), tap("3"), tap(Enter))

        // then
        sent shouldBe listOf(RatesEvent.AddRate(RateUi("EUR", "GEL", 3.0)))
    }

    @Test
    fun `adding a rate for a currency that has one opens with it`() {
        // when
        onThePage(tap(AddRate), type("us dollar", field = SheetSearch), tap("USD"))

        // then: its sheet, over the page again
        words shouldContain Reset
        words shouldNotContain WhichCurrency
        sent shouldBe emptyList()
    }

    private fun onThePage(vararg steps: () -> Unit) = tapThrough(*steps) {
        NivyPreview {
            // The keypad asks the app for a setting of its own, which a preview doesn't have.
            CompositionLocalProvider(LocalInspectionMode provides true) {
                UI(state = RateSamples.state(), onEvent = { sent += it })
            }
        }
    }

    private companion object {
        const val AddRate = "Add rate"
        const val Enter = "Enter"
        const val Reset = "Back to the market rate"
        const val WhichCurrency = "Which currency?"
        val Pound = RateUi("EUR", "GBP", 0.84123775)

        // The page has its own search, before the sheet's.
        const val SheetSearch = 1
    }
}
