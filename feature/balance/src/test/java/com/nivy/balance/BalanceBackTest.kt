package com.nivy.balance

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.navigation.BalanceScreen
import com.nivy.navigation.SettingsScreen
import com.nivy.ui.testing.BackToPageTest
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Where Balance is as it's shown again with nothing read, as once Android has made the activity anew. */
class BalanceBackTest : BackToPageTest() {
    @Test
    fun `shown again, Balance is where it was left once its month is read again`() {
        val whole = BalanceSample.State
        var state by mutableStateOf(whole)
        var left = 0f

        // when: its view model went with the activity, and the new one starts from nothing
        go(
            { navigation.navigateTo(BalanceScreen) },
            scrollDown,
            {
                left = topPlace
                navigation.navigateTo(SettingsScreen)
            },
            {
                state = whole.copy(contentPeriod = null, baseCurrencyCode = "", currentBalance = 0.0, detail = null)
                navigation.back()
            },
            { state = whole },
            timeProvider = BalanceSample.November9,
        ) { shown ->
            if (shown is BalanceScreen) UI(state = state)
        }

        // then
        left shouldBeGreaterThan 0f
        topPlace shouldBe left
    }
}
