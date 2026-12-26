package com.nivy.paymentnotifications

import com.nivy.ui.testing.OpenedPageHeaderTest
import com.nivy.wallet.NivyPreview
import org.junit.Test

/** The arrow and the title of the payments from notifications sit where every page's do. */
class PaymentsHeaderLayoutTest : OpenedPageHeaderTest() {
    // Its title goes on onto a second line, so its middle isn't the arrow's.
    @Test
    fun `the arrow is where every page has it`() = assertHeader(hasTitle = false) {
        NivyPreview { PaymentNotificationsUI(PaymentNotificationsState(PaymentsPage.FirstTime)) {} }
    }

    @Test
    fun `the header of the apps to choose is where every page has it`() = assertHeader {
        NivyPreview { PaymentAppsUI(PaymentAppsState(PaymentsSample.Apps)) {} }
    }

    @Test
    fun `the header of the last 30 days is where every page has it`() = assertHeader {
        NivyPreview { PaymentsCaughtUI(PaymentsCaughtState(PaymentsSample.LastDays)) {} }
    }
}
