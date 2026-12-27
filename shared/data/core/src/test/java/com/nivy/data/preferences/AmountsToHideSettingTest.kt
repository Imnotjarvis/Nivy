package com.nivy.data.preferences

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AmountGroup.BALANCES
import com.nivy.base.model.AmountGroup.INCOME
import com.nivy.base.model.AmountGroup.SPENDING
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** Which amounts Hide amounts hides: all of them until some are chosen, and never none. */
@OptIn(ExperimentalCoroutinesApi::class)
class AmountsToHideSettingTest {
    private val store = InMemoryPreferencesDataStore()
    private val preferences = AppPreferences(store)

    @Test
    fun `it hides all of them until some are chosen, and then those, also as the app starts again`() = runTest {
        preferences.amountsToHide.first() shouldBe AmountGroup.All

        listOf(setOf(BALANCES), setOf(INCOME, SPENDING), AmountGroup.All).forEach { chosen ->
            // when
            preferences.setAmountsToHide(chosen)

            // then
            withClue(chosen) { AppPreferences(store).amountsToHide.first() shouldBe chosen }
        }
    }

    @Test
    fun `choosing them leaves the switch as it is`() = runTest {
        preferences.setAmountsToHide(setOf(BALANCES))
        preferences.hideAmounts.first() shouldBe false

        preferences.setHideAmounts(true)
        preferences.amountsToHide.first() shouldBe setOf(BALANCES)
    }

    @Test
    fun `none of them, or none this version knows, is all of them, and one it doesn't know is left out`() = runTest {
        listOf(
            emptySet<String>() to AmountGroup.All,
            setOf("SAVINGS") to AmountGroup.All,
            setOf("INCOME", "SAVINGS") to setOf(INCOME),
        ).forEach { (kept, hidden) ->
            // given
            store.edit { it[stringSetPreferencesKey("amounts_to_hide")] = kept }

            // then
            withClue(kept) { preferences.amountsToHide.first() shouldBe hidden }
        }
    }

    @Test
    fun `it's told as it changes, and not when another setting does`() = runTest {
        // given
        val told = mutableListOf<Set<AmountGroup>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { preferences.amountsToHide.toList(told) }

        // when
        preferences.setHideAmounts(true)
        preferences.setAmountsToHide(AmountGroup.All)
        preferences.setAmountsToHide(setOf(SPENDING))

        // then
        told shouldBe listOf(AmountGroup.All, setOf(SPENDING))
    }
}
