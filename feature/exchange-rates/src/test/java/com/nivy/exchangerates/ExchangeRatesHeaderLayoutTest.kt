package com.nivy.exchangerates

import com.nivy.ui.testing.OpenedPageHeaderTest
import com.nivy.wallet.NivyPreview
import org.junit.Test

/** Exchange rates' arrow and title sit where every page's do. */
class ExchangeRatesHeaderLayoutTest : OpenedPageHeaderTest() {
    @Test
    fun `the header is where every page has it`() = assertHeader {
        NivyPreview { UI(state = RateSamples.state(), onEvent = {}) }
    }
}
