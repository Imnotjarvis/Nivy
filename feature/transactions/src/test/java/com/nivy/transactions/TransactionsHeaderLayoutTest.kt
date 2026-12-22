package com.nivy.transactions

import com.nivy.transactions.PageSample.Today24
import com.nivy.ui.testing.OpenedPageHeaderTest
import com.nivy.wallet.NivyPreview
import org.junit.Test

/** An account's arrow, its name under it, on its color, sits where every page's does. */
class TransactionsHeaderLayoutTest : OpenedPageHeaderTest() {
    @Test
    fun `the arrow is where every page has it`() = assertHeader(hasTitle = false) {
        NivyPreview(timeProvider = Today24) { SamplePage(PageSample.State) }
    }
}
