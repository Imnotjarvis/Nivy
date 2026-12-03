package com.nivy.data.preferences

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nivy.base.model.BottomBarStyle
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test

class BottomBarStyleSettingTest {
    private val store = InMemoryPreferencesDataStore()
    private val preferences = AppPreferences(store)

    @Test
    fun `the style defaults to Pill and the chosen style is saved`() = runTest {
        preferences.bottomBarStyle.first() shouldBe BottomBarStyle.PILL

        preferences.setBottomBarStyle(BottomBarStyle.CLASSIC)
        AppPreferences(store).bottomBarStyle.first() shouldBe BottomBarStyle.CLASSIC

        preferences.setBottomBarStyle(BottomBarStyle.PILL)
        AppPreferences(store).bottomBarStyle.first() shouldBe BottomBarStyle.PILL
    }

    @Test
    fun `an unknown style falls back to Pill`() = runTest {
        store.edit { it[stringPreferencesKey("bottom_bar_style")] = "FLOATING" }

        preferences.bottomBarStyle.first() shouldBe BottomBarStyle.PILL
    }
}
