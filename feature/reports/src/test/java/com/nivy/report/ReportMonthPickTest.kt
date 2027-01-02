package com.nivy.report

import com.nivy.reports.UI
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import org.junit.Test

/** A finger on a report's months, October to December, which opens on the last. */
class ReportMonthPickTest : FingerTest() {
    @Test
    fun `a tap on a month says what came in and went out in it`() {
        touches({ NivyPreview(timeProvider = ReportSample.December14) { UI(state = ReportSample.Results) } }) {
            // given
            touch(listOf(part("By month").at(across = 0.5f)))
            rest()
            part("In December")

            // when
            touch(listOf(part("income_expense_chart").at(across = 0.5f / 3)))
            rest()

            // then: each is found as it's said
            part("In October")
            part("145.26 EUR out")
        }
    }
}
