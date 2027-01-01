package com.nivy.reports.trends

import com.nivy.navigation.MainScreen
import com.nivy.navigation.ReportScreen
import com.nivy.ui.testing.BackToPageTest
import org.junit.Test

/** Where Trends is once a page opened from it is gone back from. */
class TrendsBackTest : BackToPageTest() {
    @Test
    fun `back from a page opened from it, Trends is where it was left`() {
        foundWhereItWasLeft(
            screen = MainScreen,
            timeProvider = TrendsSample.November9,
            open = { navigation.navigateTo(ReportScreen) },
        ) {
            TrendsUi(state = TrendsSample.State, onEvent = {})
        }
    }
}
