package com.nivy.exchangerates

import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The exchange rates: those set by hand and the downloaded ones, in light and dark, in both color
 * modes; and, in light alone, a search that finds nothing, no rates at all, and the page in text half
 * as large again on a phone 360 dp wide. Without the system bars, which would be drawn over the back
 * bar.
 */
@RunWith(TestParameterInjector::class)
class ExchangeRatesScreenPaparazziTest : PaparazziScreenshotTest(showSystemUi = false) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the exchange rates`(@TestParameter theme: PaparazziTheme, @TestParameter colors: Colors) =
        page(RateSamples.state(), theme, colors)

    @Test
    fun `snapshot a search that finds nothing`() = page(RateSamples.state(query = "xyz"))

    @Test
    fun `snapshot no rates yet`() = page(RateSamples.state(byHand = emptyList(), downloaded = emptyList()))

    // A name with no room beside its rate has the rate under it.
    @Test
    fun `snapshot the exchange rates in large text on a phone 360 dp wide`() {
        paparazzi.unsafeUpdateConfig(
            deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260, fontScale = 1.5f)
        )
        page(RateSamples.state(byHand = listOf("BGN" to 1.95583, "IDR" to 17812.345678)))
    }

    private fun page(
        state: RatesState,
        theme: PaparazziTheme = PaparazziTheme.Light,
        colors: Colors = Colors.Default,
    ) = snapshot(theme, minimal = colors == Colors.Minimal) {
        NivyPreview(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
            UI(state = state, onEvent = {})
        }
    }
}
