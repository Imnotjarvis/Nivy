package com.nivy.widget.look

import androidx.compose.ui.unit.dp
import app.cash.turbine.test
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.Theme
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.AppSettings
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import com.nivy.domain.WidgetCornerRadius
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test

class WidgetLookSettingsTest {
    private val preferences = AppPreferences(InMemoryPreferencesDataStore())

    // A phone whose screen's corners are 32 dp, from Android 12.
    private val phone = mockk<WidgetCornerRadius> {
        coEvery { dp() } coAnswers { preferences.cornerRadius.first()?.toFloat() ?: 32f }
    }

    @Test
    fun `before anything is chosen, a widget looks as the app does`() = runTest {
        WidgetLookSettings(preferences, phone).look.first() shouldBe Untouched
    }

    @Test
    fun `each setting chosen while a widget is composed changes its look at once`() = runTest {
        WidgetLookSettings(preferences, phone).look.test {
            awaitItem() shouldBe Untouched

            preferences.setTheme(Theme.DARK)
            awaitItem() shouldBe Untouched.copy(theme = Theme.DARK)

            preferences.setColorPalette(ColorPalette.PINK)
            awaitItem() shouldBe Untouched.copy(theme = Theme.DARK, palette = ColorPalette.PINK)

            preferences.setMinimalColors(true)
            val minimal = Untouched.copy(theme = Theme.DARK, palette = ColorPalette.PINK, minimal = true)
            awaitItem() shouldBe minimal

            preferences.setCornerRadius(8)
            awaitItem() shouldBe minimal.copy(cornerRadius = 8.dp)

            preferences.setCornerRadius(null)
            awaitItem() shouldBe minimal
        }
    }

    @Test
    fun `the first look has the theme that's stored, not the phone's for a moment`() = runTest {
        // given
        preferences.saveSettings(AppSettings(theme = Theme.DARK, baseCurrency = "EUR", bufferAmount = 0.0))

        // then
        WidgetLookSettings(preferences, phone).look.first() shouldBe Untouched.copy(theme = Theme.DARK)
    }

    @Test
    fun `before Android 12, where the radius can't be followed, it's the 16 dp of the drawables`() = runTest {
        // given
        preferences.setCornerRadius(40)
        val before12 = mockk<WidgetCornerRadius> { coEvery { dp() } returns null }

        // then
        WidgetLookSettings(preferences, before12).look.first().cornerRadius shouldBe 16.dp
    }

    private companion object {
        val Untouched = WidgetLook(Theme.AUTO, ColorPalette.NIVY, minimal = false, cornerRadius = 32.dp)
    }
}
