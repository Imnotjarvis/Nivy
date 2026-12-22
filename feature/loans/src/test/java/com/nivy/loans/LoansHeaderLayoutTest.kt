package com.nivy.loans

import com.nivy.loans.loan.LoanScreenUiTest
import com.nivy.ui.testing.OpenedPageHeaderTest
import com.nivy.wallet.NivyPreview
import org.junit.Test
import com.nivy.loans.loandetails.UI as LoanPage

/** The loans' arrow and title sit where every page's do, and a loan's arrow, its name under it, on its color. */
class LoansHeaderLayoutTest : OpenedPageHeaderTest() {
    @Test
    fun `the list's header is where every page has it`() = assertHeader { LoanScreenUiTest(isDark = false) }

    @Test
    fun `a loan's arrow is where every page has it`() = assertHeader(hasTitle = false) {
        NivyPreview(timeProvider = LoanSamples.FixedTime) {
            LoanPage(state = LoanSamples.pageState(LoanSamples.Car, LoanSamples.CarRecords))
        }
    }
}
