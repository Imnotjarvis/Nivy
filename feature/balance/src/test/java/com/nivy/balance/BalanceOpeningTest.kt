package com.nivy.balance

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The Balance page opened for the first time: under its title and month, nothing until all of it is read. */
class BalanceOpeningTest : PageTapTest() {
    @Test
    fun `opened for the first time, the page shows its title and month alone, then all the rest at once`() {
        // given nothing read yet
        var state by mutableStateOf(
            BalanceSample.State.copy(contentPeriod = null, baseCurrencyCode = "", currentBalance = 0.0, detail = null),
        )

        // when
        tapThrough({ state = BalanceSample.State }) {
            NivyPreview(timeProvider = BalanceSample.November9) { UI(state = state) }
        }

        // then
        val (opening, whole) = read.distinct()
        opening shouldBe listOf("Balance", "November")
        whole shouldContainAll listOf("8,109.55 EUR", "7,421.01 EUR", "-688.54\u00A0EUR planned by Nov 30", "Fixed")
        read.last() shouldBe whole
    }
}
