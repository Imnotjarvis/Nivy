package com.nivy.balance

import com.nivy.balance.detail.FreeToSpendPanel
import com.nivy.ui.testing.LaidOutTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Two figures on one line of a panel: side by side, or one under the other, never run together. */
class LargeTextLinesTest : LaidOutTest() {
    @Test
    fun `what's left goes under what's spent where larger text leaves them no room`() {
        // when
        panel(textSize = 1f)

        // then
        level(Left) shouldBe level(Spent)

        // when
        panel(textSize = 1.3f)

        // then
        level(Left) shouldBeGreaterThan level(Spent) + ALine
    }

    // The panel of the spending money left, on its own: the page says what's spent under its budgets too.
    private fun panel(textSize: Float) = draw(width = 360, textSize) {
        NivyPreview(timeProvider = BalanceSample.November9) {
            FreeToSpendPanel(checkNotNull(BalanceSample.State.detail?.freeToSpend), currency = "EUR")
        }
    }

    private companion object {
        const val Spent = "352.85 EUR spent"
        const val Left = "598.61 EUR left"

        // As far down as the text is tall, in dp, at least.
        const val ALine = 12f
    }
}
