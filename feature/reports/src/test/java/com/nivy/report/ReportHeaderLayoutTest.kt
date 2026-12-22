package com.nivy.report

import androidx.compose.foundation.ExperimentalFoundationApi
import com.nivy.reports.UI
import com.nivy.ui.testing.OpenedPageHeaderTest
import com.nivy.wallet.NivyPreview
import org.junit.Test

/** Reports' arrow and title sit where every page's do, with its two buttons and with one. */
@OptIn(ExperimentalFoundationApi::class)
class ReportHeaderLayoutTest : OpenedPageHeaderTest() {
    @Test
    fun `the header is where every page has it`() = assertHeader {
        NivyPreview(timeProvider = ReportSample.December14) { UI(state = ReportSample.Results) }
    }

    @Test
    fun `the header stays put before there's a report`() = assertHeader {
        NivyPreview(timeProvider = ReportSample.December14) { UI(state = ReportSample.NoFilter) }
    }
}
