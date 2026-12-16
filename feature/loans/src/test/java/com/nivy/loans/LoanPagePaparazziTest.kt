package com.nivy.loans

import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.loans.loandetails.LoanDetailsScreenState
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith
import com.nivy.loans.loandetails.UI as LoanPage

/**
 * A loan's page, on a phone tall enough to show its payments: the car borrowed, with its payments,
 * Mum's money with none yet, and the laptop lent, with the money got back; in light and dark, in
 * both color modes.
 */
@RunWith(TestParameterInjector::class)
class LoanPagePaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the car's page with its payments`() =
        page(LoanSamples.pageState(LoanSamples.Car, LoanSamples.CarRecords))

    @Test
    fun `snapshot a loan with no payments`() = page(LoanSamples.pageState(LoanSamples.Mum, emptyList()))

    @Test
    fun `snapshot a lent loan's page`() =
        page(LoanSamples.pageState(LoanSamples.Laptop, listOf(LoanSamples.LaptopGotBack)))

    // The page with [state], on the samples' stopped clock.
    private fun page(state: LoanDetailsScreenState) {
        paparazzi.unsafeUpdateConfig(deviceConfig = TallPhone)
        snapshot(theme, minimal = colors == Colors.Minimal) {
            val dark = theme == PaparazziTheme.Dark
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = LoanSamples.FixedTime) {
                LoanPage(state = state)
            }
        }
    }

    private companion object {
        // 1,400 dp tall.
        val TallPhone = DeviceConfig.PIXEL_6_PRO.copy(screenHeight = 4_900)
    }
}
