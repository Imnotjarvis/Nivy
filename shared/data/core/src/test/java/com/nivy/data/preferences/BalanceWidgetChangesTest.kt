package com.nivy.data.preferences

import com.nivy.base.model.ColorPalette
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.Theme
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BalanceWidgetChangesTest {
    private val preferences = AppPreferences(InMemoryPreferencesDataStore())

    @Test
    fun `each change of a setting the balance widget draws with is told once`() = runTest {
        // given
        val changes = changes()

        // when
        preferences.setTheme(Theme.AMOLED_DARK)
        preferences.setColorPalette(ColorPalette.OCEAN)
        preferences.setMinimalColors(true)
        preferences.setHideCurrentBalance(true)
        preferences.setHideIncome(true)
        preferences.setAppLockEnabled(true)
        preferences.setStartDayOfMonth(15)
        preferences.setDateFormat(DateDisplayFormat.ISO)

        // then
        changes.size shouldBe 8
    }

    @Test
    fun `nothing is told for the settings as they are, nor for a setting the widget doesn't draw with`() = runTest {
        // given
        val changes = changes()

        // when
        preferences.setPieChartByAccount(true)
        preferences.setShowNotifications(false)

        // then
        changes.size shouldBe 0
    }

    // What the flow tells from here on, as it tells it.
    private fun TestScope.changes(): List<Unit> = mutableListOf<Unit>().also { changes ->
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            preferences.balanceWidgetChanges.toList(changes)
        }
    }
}
