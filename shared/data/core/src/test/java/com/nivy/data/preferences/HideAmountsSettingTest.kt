package com.nivy.data.preferences

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** The one setting that hides every amount, also on a phone that had Hide balance and Hide income before it. */
class HideAmountsSettingTest {
    private val store = InMemoryPreferencesDataStore()
    private val preferences = AppPreferences(store)

    private val hideBalance = booleanPreferencesKey("hide_current_balance")
    private val hideIncome = booleanPreferencesKey("hide_income")

    @Test
    fun `amounts show until they're hidden, and again once that's off`() = runTest {
        preferences.hideAmounts.first() shouldBe false

        preferences.setHideAmounts(true)
        preferences.hideAmounts.first() shouldBe true

        preferences.setHideAmounts(false)
        preferences.hideAmounts.first() shouldBe false
    }

    @Test
    fun `a phone that hid its balance or its income hides every amount after the update`() = runTest {
        listOf(true to false, false to true, true to true).forEach { (balance, income) ->
            // given
            store.edit {
                it[hideBalance] = balance
                it[hideIncome] = income
            }

            // then
            withClue("Hide balance $balance, Hide income $income") { preferences.hideAmounts.first() shouldBe true }
        }
    }

    @Test
    fun `a phone that had only one of them set hides every amount too`() = runTest {
        store.edit { it[hideIncome] = true }

        preferences.hideAmounts.first() shouldBe true
    }

    @Test
    fun `a phone that had both off shows its amounts`() = runTest {
        store.edit {
            it[hideBalance] = false
            it[hideIncome] = false
        }

        preferences.hideAmounts.first() shouldBe false
    }

    @Test
    fun `turned off after the update, it stays off, and the settings it took the place of are gone`() = runTest {
        // given
        store.edit {
            it[hideBalance] = true
            it[hideIncome] = true
        }

        // when
        preferences.setHideAmounts(false)

        // then: also as the app starts again
        AppPreferences(store).hideAmounts.first() shouldBe false
        store.data.first().asMap().mapKeys { it.key.name } shouldBe mapOf("hide_amounts" to false)
    }
}
