package com.nivy.exchangerates

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Rates aren't amounts of the person's: they show also while the app hides its amounts. */
class RatesWhileHiddenTest : HiddenAmountsTest() {
    @Test
    fun `the page and a rate's sheet read the same with the amounts hidden`() {
        // given
        val shown = onThePage(hidden = false)

        // when
        val hidden = onThePage(hidden = true)

        // then
        hidden shouldBe shown
        hidden.first() shouldContainAll listOf("USD", "1.09", "GBP", "0.84124")
    }

    // What the page says, then with the pound's sheet over it.
    private fun onThePage(hidden: Boolean): List<List<String>> {
        val frames = mutableListOf<List<String>>()
        AmountPrivacy.hidden = hidden
        tapThrough({ frames += said }, tap("GBP")) {
            NivyPreview {
                // The keypad asks the app for a setting of its own, which a preview doesn't have.
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    UI(state = RateSamples.state(), onEvent = {})
                }
            }
        }
        return frames + listOf(said)
    }
}
