package com.nivy.piechart

import androidx.compose.foundation.ExperimentalFoundationApi
import com.nivy.ui.testing.OpenedPageHeaderTest
import com.nivy.wallet.NivyPreview
import org.junit.Test

/** Expenses' and a budget's arrow and title, the budget's name, sit where every page's do. */
@OptIn(ExperimentalFoundationApi::class)
class PieChartHeaderLayoutTest : OpenedPageHeaderTest() {
    @Test
    fun `Expenses' header is where every page has it`() = assertHeader {
        NivyPreview(timeProvider = PieChartSample.November9) { UI(state = PieChartSample.State) }
    }

    @Test
    fun `a budget's header is where every page has it`() = assertHeader { BudgetPageUiTest(isDark = false) }
}
