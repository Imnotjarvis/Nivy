package com.nivy.data.preferences

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nivy.base.model.ColorStrength
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ColorStrengthSettingTest {
    private val store = InMemoryPreferencesDataStore()
    private val preferences = AppPreferences(store)

    @Test
    fun `items' colors are soft tints until another strength is chosen`() = runTest {
        preferences.colorStrength.first() shouldBe ColorStrength.SOFT

        preferences.setColorStrength(ColorStrength.FULL)

        preferences.colorStrength.first() shouldBe ColorStrength.FULL
    }

    @Test
    fun `a strength this version doesn't have is soft`() = runTest {
        // given one a later version might add, or one an earlier one had
        store.edit { it[stringPreferencesKey("color_strength")] = "VIVID" }

        // then
        preferences.colorStrength.first() shouldBe ColorStrength.SOFT
    }
}
