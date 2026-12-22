package com.nivy.data.preferences

import androidx.datastore.preferences.core.edit
import com.nivy.base.model.Theme
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test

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
    fun `whoever picked Black, the second dark theme there was, has Dark`() = runTest {
        // given: as the version that had it saved it
        preferences.setBaseCurrency("EUR")
        dataStore.edit { it[AppPreferences.ThemeName] = "AMOLED_DARK" }

        // then: not the phone's theme, as for a name that can't be read
        preferences.settings()?.theme shouldBe Theme.DARK
    }
}
