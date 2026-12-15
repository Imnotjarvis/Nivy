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
    fun `the bottom bar is pill-shaped until classic is chosen, and back`() = runTest {
        preferences.bottomBarStyle.first() shouldBe BottomBarStyle.PILL

        preferences.setBottomBarStyle(BottomBarStyle.CLASSIC)
        preferences.bottomBarStyle.first() shouldBe BottomBarStyle.CLASSIC

        preferences.setBottomBarStyle(BottomBarStyle.PILL)
        preferences.bottomBarStyle.first() shouldBe BottomBarStyle.PILL
    }

    @Test
    fun `the island, a style the app no longer has, is read back as pill-shaped`() = runTest {
        // given a phone that chose it before it was removed
        store.edit { it[stringPreferencesKey("bottom_bar_style")] = "ISLAND" }

        // then
        preferences.bottomBarStyle.first() shouldBe BottomBarStyle.PILL
    }

    @Test
    fun `a style this version doesn't have is pill-shaped`() = runTest {
        // given one a later version might add, or one an earlier one had
        store.edit { it[stringPreferencesKey("bottom_bar_style")] = "FLOATING" }

        // then
        preferences.bottomBarStyle.first() shouldBe BottomBarStyle.PILL
    }
}
