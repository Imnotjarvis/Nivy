package com.nivy.transactions.figure

import com.nivy.ui.testing.OpenedPageHeaderTest
import com.nivy.wallet.NivyPreview
import org.junit.Test

/** The arrow and title of a figure's page sit where every page's do, before its transactions are read too. */
class FigureHeaderLayoutTest : OpenedPageHeaderTest() {
    @Test
    fun `the arrow and the title are where every page has them`() = assertHeader {
        NivyPreview(timeProvider = FigureSample.November9) {
            FigureUi(screen = FigureSample.Expenses, state = FigureSample.ExpensesState)
        }
    }

    @Test
    fun `they're there before the transactions are`() = assertHeader {
        NivyPreview(timeProvider = FigureSample.November9) {
            FigureUi(screen = FigureSample.Expenses, state = FigureSample.ExpensesState.copy(content = null))
        }
    }
}
