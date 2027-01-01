package com.nivy.home

import com.nivy.navigation.MainScreen
import com.nivy.navigation.SettingsScreen
import com.nivy.ui.testing.BackToPageTest
import com.nivy.ui.testing.phoneAt2x
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Where Home is once a page opened from it is gone back from, and its menu as it opens again. */
class HomeBackTest : BackToPageTest() {
    // Too low for the menu as well.
    override val phone = phoneAt2x(width = 600, height = 640)

    @Test
    fun `back from a page opened from it, Home is where it was left`() {
        foundWhereItWasLeft(MainScreen, FullHomeDay, open = { navigation.navigateTo(SettingsScreen) }) {
            HomeUi(uiState = FullHome, onEvent = {})
        }
    }

    @Test
    fun `the menu opens at its top, however far down it was left`() {
        var left = 0f

        // when
        go(
            tapNamed("Quick access"),
            scrollDown,
            { left = topPlace },
            { navigation.navigateTo(SettingsScreen) },
            { navigation.back() },
            tapNamed("Quick access"),
            timeProvider = FullHomeDay,
        ) { shown ->
            if (shown == MainScreen) HomeUi(uiState = FullHome.copy(insights = true), onEvent = {})
        }

        // then
        left shouldBeGreaterThan 0f
        topPlace shouldBe 0f
    }
}
