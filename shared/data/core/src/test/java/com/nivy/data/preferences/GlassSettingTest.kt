package com.nivy.data.preferences

import androidx.datastore.preferences.core.intPreferencesKey
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test

class GlassSettingTest {
    private val store = InMemoryPreferencesDataStore()
    private val preferences = AppPreferences(store)

    @Test
    fun `glass is off until it's set, and back`() = runTest {
        preferences.glass.first() shouldBe 0

        preferences.setGlass(60)
        preferences.glass.first() shouldBe 60
        store.data.first()[intPreferencesKey("glass")] shouldBe 60

        preferences.setGlass(0)
        preferences.glass.first() shouldBe 0
    }

    @Test
    fun `a percent out of range is kept within 0 to 100`() = runTest {
        preferences.setGlass(150)
        preferences.glass.first() shouldBe 100

        preferences.setGlass(-5)
        preferences.glass.first() shouldBe 0
    }
}
