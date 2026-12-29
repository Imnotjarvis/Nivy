package com.nivy.simulator.item

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.simulator.SimulatorSample
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.Test

/** What the interest rate's row says once the payment is typed: the rate it works out to, or why there's none. */
class RateRowTest : PageTapTest() {
    private val loan = ItemDraft.of(SimulatorSample.Items.first()).typingPayment()
    private var sheet by mutableStateOf(SimulatorSample.sheet(loan))

    @Test
    fun `it says the rate, or what's missing or wrong`() {
        // given
        val said = mutableListOf<String>()
        val drafts = listOf(
            loan,
            loan.copy(price = 0.0, downPayment = 0.0),
            loan.copy(downPayment = 15_900.0),
            loan.copy(payment = 0.0),
            loan.copy(payment = 150.0),
            loan.copy(payment = 20_000.0),
        )
        val steps = drafts.flatMap { draft ->
            listOf(
                { sheet = SimulatorSample.sheet(draft) },
                { said += words[words.lastIndexOf("Interest rate") + 1] },
            )
        }

        // when
        tapThrough(*steps.toTypedArray(), phone = phoneAt2x(height = 2_700)) {
            NivyPreview(timeProvider = SimulatorSample.November9) {
                ItemSheetModal(sheet, currency = "EUR", baseCurrency = "EUR") {}
            }
        }

        // then
        said shouldBe listOf(
            "6.45% TAN",
            "No price yet",
            "Nothing to borrow",
            "No payment yet",
            "Payment too low",
            "Payment too high",
        )
    }
}
