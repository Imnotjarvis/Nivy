package com.nivy.data.preferences

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.NumberDisplayFormat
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
    private val store = InMemoryPreferencesDataStore()
    private val preferences = AppPreferences(store)

    @Test
    fun `each change of a setting the balance widget draws with is told once`() = runTest {
        // given
        val changes = changes()

        // when
        preferences.setTheme(Theme.DARK)
        preferences.setColorPalette(ColorPalette.OCEAN)
        preferences.setMinimalColors(true)
        preferences.setHideAmounts(true)
        preferences.setAmountsToHide(setOf(AmountGroup.BALANCES))
        preferences.setAppLockEnabled(true)
        preferences.setStartDayOfMonth(15)
        preferences.setDateFormat(DateDisplayFormat.ISO)
        preferences.setNumberFormat(NumberDisplayFormat.COMMA)

        // then
        changes.size shouldBe 9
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

    @Test
    fun `hiding the amounts is told once on a phone that hid its balance and income before, as they show`() = runTest {
        // given
        store.edit {
            it[booleanPreferencesKey("hide_current_balance")] = true
            it[booleanPreferencesKey("hide_income")] = true
        }
        val changes = changes()

        // when: set as it is, then turned off
        preferences.setHideAmounts(true)
        changes.size shouldBe 0
        preferences.setHideAmounts(false)

        // then
        changes.size shouldBe 1
    }

    // What the flow tells from here on, as it tells it.
    private fun TestScope.changes(): List<Unit> = mutableListOf<Unit>().also { changes ->
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            preferences.balanceWidgetChanges.toList(changes)
        }
    }
}
