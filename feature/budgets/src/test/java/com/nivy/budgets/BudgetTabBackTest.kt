package com.nivy.budgets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.navigation.MainScreen
import com.nivy.navigation.SettingsScreen
import com.nivy.ui.testing.BackToPageTest
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

/** Where the Budget tab is once a page opened from it is gone back from, and its sheet as it opens again. */
class BudgetTabBackTest : BackToPageTest() {
    @Test
    fun `back from a budget's page, the tab is where it was left`() {
        foundWhereItWasLeft(MainScreen, timeProvider = SampleToday, open = tap("Leisure")) {
            UI(state = SampleBudgetState)
        }
    }

    @Test
    fun `back from a budget's page that went to another month, the tab is where it was left once that's there`() {
        val december = TimePeriod(month = Month.fromMonthValue(12), year = 2026)
        var state by mutableStateOf(SampleBudgetState)
        var left = 0f

        // when
        go(
            scrollDown,
            { left = topPlace },
            tap("Leisure"),
            {
                state = state.copy(period = december, contentPeriod = null, budgets = persistentListOf(), split = null)
                navigation.back()
            },
            { state = SampleBudgetState.copy(period = december, contentPeriod = december) },
            timeProvider = SampleToday,
        ) { shown ->
            if (shown == MainScreen) UI(state = state)
        }

        // then
        left shouldBeGreaterThan 0f
        topPlace shouldBe left
    }

    @Test
    fun `the buckets' sheet opens at its top, however far down it was left`() {
        val left = mutableListOf<Float>()
        val opened = mutableListOf<Float>()

        // when: closed, then left for another page
        go(
            tap("Change the buckets"),
            scrollDown,
            { left += topPlace },
            closeSheet(),
            tap("Change the buckets"),
            { opened += topPlace },
            scrollDown,
            { left += topPlace },
            { navigation.navigateTo(SettingsScreen) },
            { navigation.back() },
            tap("Change the buckets"),
            { opened += topPlace },
            timeProvider = SampleToday,
        ) { shown ->
            if (shown == MainScreen) UI(state = SampleBudgetState)
        }

        // then
        left.min() shouldBeGreaterThan 0f
        opened shouldBe listOf(0f, 0f)
    }
}
