package com.nivy.simulator

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.navigation.SettingsScreen
import com.nivy.navigation.SimulatorScreen
import com.nivy.ui.testing.BackToPageTest
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Where the simulator is as it's shown again: after the lock, or as Android recreates it. */
class SimulatorBackTest : BackToPageTest() {
    @Test
    fun `shown again, the simulator is where it was left once its months are worked out again`() {
        val whole = SimulatorSample.state()
        var state by mutableStateOf(whole)
        var left = 0f

        // when: its view model went with the page, and the new one starts from nothing
        go(
            { navigation.navigateTo(SimulatorScreen()) },
            scrollDown,
            {
                left = topPlace
                navigation.navigateTo(SettingsScreen)
            },
            {
                state = whole.copy(loaded = false, ahead = null, projection = null, room = null)
                navigation.back()
            },
            { state = whole },
            timeProvider = SimulatorSample.November9,
        ) { shown ->
            if (shown is SimulatorScreen) SimulatorUi(state = state, onEvent = {})
        }

        // then
        left shouldBeGreaterThan 0f
        topPlace shouldBe left
    }
}
