package com.nivy.report

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.reports.ReportScreenEvent
import com.nivy.reports.UI
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import org.junit.Test

/** What a report with a transfer reads as its switch counts the transfers in the totals and leaves them out. */
class TransfersSwitchTapTest : PageTapTest() {
    private var state by mutableStateOf(ReportSample.WithTransfer)

    @Test
    fun `counting the transfers takes the line on them away`() {
        // when
        onThePage(tap(CountThem))

        // then
        words shouldContain Counted
        words shouldNotContain TransferredOut
    }

    @Test
    fun `leaving the transfers out again brings their line back`() {
        // when
        onThePage(tap(CountThem), tap(Counted))

        // then
        words shouldContain CountThem
        words shouldContain TransferredOut
    }

    @OptIn(ExperimentalFoundationApi::class)
    private fun onThePage(vararg steps: () -> Unit) = tapThrough(*steps) {
        NivyPreview(timeProvider = ReportSample.December14) {
            UI(
                state = state,
                onEventHandler = { event ->
                    if (event is ReportScreenEvent.OnTreatTransfersAsIncomeExpense) {
                        state = if (event.transfersAsIncomeExpense) {
                            ReportSample.TransfersCounted
                        } else {
                            ReportSample.WithTransfer
                        }
                    }
                },
            )
        }
    }

    private companion object {
        const val CountThem = "Count transfers in the totals"
        const val Counted = "Transfers counted in the totals"
        const val TransferredOut = "Including 300.00 EUR transferred out"
    }
}
