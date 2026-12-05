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
    fun `the island is stored and read back`() = runTest {
        // when
        preferences.setBottomBarStyle(BottomBarStyle.ISLAND)

        // then: by its name, which never changes
        preferences.bottomBarStyle.first() shouldBe BottomBarStyle.ISLAND
        store.data.first()[stringPreferencesKey("bottom_bar_style")] shouldBe "ISLAND"
    }

    @Test
    fun `a style this version doesn't have is pill-shaped`() = runTest {
        // given one a later version might add, or one an earlier one had
        store.edit { it[stringPreferencesKey("bottom_bar_style")] = "FLOATING" }

        // then
        preferences.bottomBarStyle.first() shouldBe BottomBarStyle.PILL
    }
}
