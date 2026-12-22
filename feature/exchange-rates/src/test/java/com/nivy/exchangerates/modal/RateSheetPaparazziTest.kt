package com.nivy.exchangerates.modal

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.exchangerates.RateSamples
import com.nivy.exchangerates.UI
import com.nivy.exchangerates.sheetOf
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A rate's sheet over the page: of a rate set by hand, in light and dark, in both color modes, and,
 * in light alone, of a downloaded one. Without the system bars, which would be drawn over its buttons.
 */
@RunWith(TestParameterInjector::class)
class RateSheetPaparazziTest : PaparazziScreenshotTest(showSystemUi = false) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the sheet of a rate set by hand`(
        @TestParameter theme: PaparazziTheme,
        @TestParameter colors: Colors,
    ) = sheet(currency = "USD", theme, colors)

    @Test
    fun `snapshot the sheet of a downloaded rate`() = sheet(currency = "GBP")

    private fun sheet(
        currency: String,
        theme: PaparazziTheme = PaparazziTheme.Light,
        colors: Colors = Colors.Default,
    ) = snapshot(theme, minimal = colors == Colors.Minimal) {
        val state = RateSamples.state()
        NivyPreview(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
            UI(state = state, onEvent = {})

            // The keypad asks the app for a setting of its own, which a preview doesn't have.
            CompositionLocalProvider(LocalInspectionMode provides true) {
                RateSheet(sheet = state.sheetOf(currency), dismiss = {}, onEvent = {})
            }
        }
    }
}
