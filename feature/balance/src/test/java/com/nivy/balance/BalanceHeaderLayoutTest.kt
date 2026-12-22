package com.nivy.balance

import com.nivy.ui.testing.OpenedPageHeaderTest
import com.nivy.wallet.NivyPreview
import org.junit.Test

/** Net worth's arrow and title sit where every page's do. */
class BalanceHeaderLayoutTest : OpenedPageHeaderTest() {
    @Test
    fun `the header is where every page has it`() = assertHeader {
        NivyPreview(timeProvider = BalanceSample.November9) { UI(state = BalanceSample.State) }
    }
}
