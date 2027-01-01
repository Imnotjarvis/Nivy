package com.nivy.onboarding.steps

import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.data.NivyCurrency
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The currency step, which offers the phone's own until another is picked. */
class OnboardingCurrencyTapTest : PageTapTest() {
    private val chosen = mutableListOf<String>()

    @Test
    fun `Next takes the phone's currency while none is picked`() {
        // when
        onTheStep(tap("Next"))

        // then
        words shouldContain "Pre-selected"
        chosen shouldBe listOf("EUR")
    }

    @Test
    fun `and the one that's picked instead, which isn't preselected any more`() {
        // when
        onTheStep(type("us dollar", field = 0), tap("USD"), tap("Next"))

        // then
        words shouldContain "Selected"
        words shouldNotContain "Pre-selected"
        chosen shouldBe listOf("USD")
    }

    private fun onTheStep(vararg steps: () -> Unit) = tapThrough(*steps) {
        NivyPreview {
            OnboardingSetCurrency(
                preselectedCurrency = checkNotNull(NivyCurrency.fromCode("EUR")),
                onSetCurrency = { chosen += it.code },
            )
        }
    }
}
