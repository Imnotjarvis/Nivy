package com.nivy.report

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.base.model.TransactionType
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.ReportScreen
import com.nivy.reports.UI
import com.nivy.ui.testing.BackToPageTest
import com.nivy.ui.testing.TestLock
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Where a report is, once a transaction in it is gone back from and as it's opened anew, and its filter's sheet. */
class ReportBackTest : BackToPageTest() {
    private val opened = EditTransactionScreen(initialTransactionId = null, type = TransactionType.EXPENSE)

    @Test
    fun `back from a transaction in it, the report is where it was left`() {
        foundWhereItWasLeft(
            screen = ReportScreen,
            timeProvider = ReportSample.December14,
            open = { navigation.navigateTo(opened) },
        ) {
            UI(state = ReportSample.Results)
        }
    }

    @Test
    fun `opened anew, the report is at its top`() {
        startsAtItsTop(ReportScreen, ReportSample.December14) { UI(state = ReportSample.Results) }
    }

    @Test
    fun `its filter opens at its top, however far down it was left`() {
        var filtering by mutableStateOf(true)
        var left = 0f

        // when
        go(
            { navigation.navigateTo(ReportScreen) },
            scrollDown,
            {
                left = topPlace
                filtering = false
            },
            { navigation.navigateTo(opened) },
            { navigation.back() },
            { filtering = true },
            timeProvider = ReportSample.December14,
        ) { shown ->
            if (shown == ReportScreen) UI(state = ReportSample.Results.copy(filterOverlayVisible = filtering))
        }

        // then
        left shouldBeGreaterThan 0f
        topPlace shouldBe 0f
    }

    @Test
    fun `its filter, open as the app locks or the phone is turned, is where it was left`() {
        val lock = TestLock()
        var left = 0f

        // when
        go(
            { navigation.navigateTo(ReportScreen) },
            scrollDown,
            { left = topPlace },
            *lock.steps,
            timeProvider = ReportSample.December14,
        ) { shown ->
            if (shown == ReportScreen) lock.Under { UI(state = ReportSample.Results.copy(filterOverlayVisible = true)) }
        }

        // then
        left shouldBeGreaterThan 0f
        topPlace shouldBe left
    }
}
