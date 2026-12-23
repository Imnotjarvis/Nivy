package com.nivy.piechart

import com.nivy.ui.testing.OpenedPageHeaderTest
import com.nivy.wallet.NivyPreview
import org.junit.Test

/** Expenses' arrow and title sit where every page's do. */
class PieChartHeaderLayoutTest : OpenedPageHeaderTest() {
    @Test
    fun `Expenses' header is where every page has it`() = assertHeader {
        NivyPreview(timeProvider = PieChartSample.November9) { UI(state = PieChartSample.State) }
    }
}
