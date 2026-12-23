package com.nivy.data.preferences

import androidx.datastore.preferences.core.edit
import com.nivy.base.model.Theme
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ThemeSettingTest {
    private val dataStore = InMemoryPreferencesDataStore()
    private val preferences = AppPreferences(dataStore)

    @Test
    fun `the theme picked is kept`() = runTest {
        // given
        preferences.setBaseCurrency("EUR")

        for (theme in Theme.entries) {
            // when
            preferences.setTheme(theme)

            // then
            preferences.settings()?.theme shouldBe theme
        }
    }

    @Test
    fun `each change of the theme is told once, and none before one is set`() = runTest {
        // given
        val told = mutableListOf<Theme>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { preferences.theme.toList(told) }

        // when
        preferences.setBaseCurrency("EUR")
        preferences.setTheme(Theme.LIGHT)
        preferences.setBaseCurrency("USD")
        preferences.setTheme(Theme.DARK)

        // then
        told shouldBe listOf(Theme.LIGHT, Theme.DARK)
    }

    @Test
    fun `whoever picked Black, the second dark theme there was, has Dark`() = runTest {
        // given: as the version that had it saved it
        preferences.setBaseCurrency("EUR")
        dataStore.edit { it[AppPreferences.ThemeName] = "AMOLED_DARK" }

        // then: not the phone's theme, as for a name that can't be read
        preferences.settings()?.theme shouldBe Theme.DARK
    }
}
