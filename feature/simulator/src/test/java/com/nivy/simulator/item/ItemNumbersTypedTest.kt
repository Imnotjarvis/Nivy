package com.nivy.simulator.item

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.simulator.SimulatorEvent
import com.nivy.simulator.SimulatorSample
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test
import java.util.Locale

/**
 * The numbers of an item's sheet as they're typed, in the format chosen where the phone's language has
 * another: the first car's loan, its rate of 6.45%, its 60 payments and its price of 15,900 EUR.
 */
class ItemNumbersTypedTest : PageTapTest() {
    private val loan = ItemDraft.of(SimulatorSample.Items.first())
    private var sheet by mutableStateOf(SimulatorSample.sheet(loan))

    @After
    fun writeNumbersAsThePhone() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    @Test
    fun `with a decimal comma on a phone in English, each is kept as it's opened and typed`() {
        // given
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA

        // when
        onTheSheet(tap(Rate), tap(Enter), tap(Payments), tap(Enter), tap(Price), tap(Enter))

        // then
        sheet.draft shouldBe loan
        words shouldContain "6,45% TAN"
        words shouldContain "15.900,00 EUR"

        // when
        onTheSheet(
            tap(Rate), *keys("7,25"), tap(Enter),
            tap(Payments), *keys("1200"), tap(Enter),
            tap(Price), *keys("16500,5+0,25"), tap(Enter),
        )

        // then
        sheet.draft shouldBe loan.copy(rate = 0.0725, payments = 1_200, price = 16_500.75)
        words shouldContain "7,25% TAN"
        words shouldContain "16.500,75 EUR"
    }

    @Test
    fun `with a decimal point on a phone in German, each is kept as it's opened and typed`() {
        // given
        Locale.setDefault(Locale.GERMANY)
        AppNumberFormat.chosen = NumberDisplayFormat.POINT

        // when
        onTheSheet(tap(Rate), tap(Enter), tap(Payments), tap(Enter), tap(Price), tap(Enter))

        // then
        sheet.draft shouldBe loan

        // when
        onTheSheet(tap(Rate), *keys("7.25"), tap(Enter), tap(Payments), *keys("1200"), tap(Enter))

        // then
        sheet.draft shouldBe loan.copy(rate = 0.0725, payments = 1_200)
        words shouldContain "7.25% TAN"
    }

    // The sheet, changed by what's typed in it as the view model changes it.
    private fun onTheSheet(vararg steps: () -> Unit) = tapThrough(*steps, phone = phoneAt2x(height = 2_700)) {
        NivyPreview(timeProvider = SimulatorSample.November9) {
            // The keypad asks the app for a setting of its own, which a preview doesn't have.
            CompositionLocalProvider(LocalInspectionMode provides true) {
                ItemSheetModal(sheet, currency = "EUR", baseCurrency = "EUR") { event ->
                    if (event is SimulatorEvent.ChangeDraft) sheet = SimulatorSample.sheet(event.draft)
                }
            }
        }
    }

    private companion object {
        const val Enter = "Enter"
        const val Rate = "Interest rate"
        const val Payments = "Monthly payments"
        const val Price = "Price"
    }
}
