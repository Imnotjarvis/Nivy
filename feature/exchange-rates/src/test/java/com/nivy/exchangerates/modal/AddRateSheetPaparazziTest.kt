package com.nivy.exchangerates.modal

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.exchangerates.RateSamples
import com.nivy.exchangerates.UI
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The choice of the currency a rate is added for, over the page, in light and dark. Without the system
 * bars, which would be drawn over its close button.
 */
@RunWith(TestParameterInjector::class)
class AddRateSheetPaparazziTest : PaparazziScreenshotTest(showSystemUi = false) {
    @Test
    fun `snapshot the currencies a rate can be added for`(@TestParameter theme: PaparazziTheme) = snapshot(theme) {
        val state = RateSamples.state()
        NivyPreview(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
            UI(state = state, onEvent = {})

            AddRateSheet(
                visible = true,
                baseCurrency = state.baseCurrency,
                names = state.names,
                dismiss = {},
                onChoose = {},
            )
        }
    }
}
