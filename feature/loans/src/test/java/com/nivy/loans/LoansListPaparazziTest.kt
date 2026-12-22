package com.nivy.loans

import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.loans.loan.LoanScreenState
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith
import com.nivy.loans.loan.UI as LoansList

/**
 * The loans list: open and paid back, with nothing paid back, with nothing open and with no loans
 * at all, in light and dark, in both color modes; the paid back loans on a tall phone; and, in
 * light alone, a long name on a phone 360 dp wide, in the usual text and in text half as large again.
 */
@RunWith(TestParameterInjector::class)
class LoansListPaparazziTest : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the loans, open and paid back`(@TestParameter theme: PaparazziTheme, @TestParameter colors: Colors) =
        list(theme, colors, LoanSamples.listState())

    @Test
    fun `snapshot the loans with nothing paid back`(
        @TestParameter theme: PaparazziTheme,
        @TestParameter colors: Colors,
    ) = list(theme, colors, LoanSamples.listState(paidBack = emptyList()))

    @Test
    fun `snapshot the loans with nothing open`(@TestParameter theme: PaparazziTheme, @TestParameter colors: Colors) =
        list(theme, colors, LoanSamples.listState(open = emptyList()))

    @Test
    fun `snapshot no loans at all`(@TestParameter theme: PaparazziTheme, @TestParameter colors: Colors) =
        list(theme, colors, LoanSamples.listState(open = emptyList(), paidBack = emptyList()))

    // The paid back loans unfolded: on a phone tall enough to show them under the open ones.
    @Test
    fun `snapshot the paid back loans`(@TestParameter theme: PaparazziTheme, @TestParameter colors: Colors) {
        paparazzi.unsafeUpdateConfig(deviceConfig = TallPhone)
        list(theme, colors, LoanSamples.listState(), paidBackUnfolded = true)
    }

    @Test
    fun `snapshot a long name on a phone 360 dp wide`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone)
        list(PaparazziTheme.Light, Colors.Default, LoanSamples.listState(open = WithLongName))
    }

    // A name with no room beside its amount has the amount under it. 1,500 dp tall, for every row.
    @Test
    fun `snapshot a long name in large text on a phone 360 dp wide`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone.copy(screenHeight = 5_250, fontScale = 1.5f))
        list(PaparazziTheme.Light, Colors.Default, LoanSamples.listState(open = WithLongName), paidBackUnfolded = true)
    }

    // The list with [state], on the samples' stopped clock.
    private fun list(theme: PaparazziTheme, colors: Colors, state: LoanScreenState, paidBackUnfolded: Boolean = false) =
        snapshot(theme, minimal = colors == Colors.Minimal) {
            val dark = theme == PaparazziTheme.Dark
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = LoanSamples.FixedTime) {
                LoansList(state = state, paidBackUnfolded = paidBackUnfolded)
            }
        }

    private companion object {
        // 360 dp wide at the Pixel 6 Pro's density, 3.5 pixels a dp.
        val NarrowPhone = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260)

        // 1,200 dp tall.
        val TallPhone = DeviceConfig.PIXEL_6_PRO.copy(screenHeight = 4_200)

        val WithLongName = listOf(
            LoanSamples.CarShown,
            LoanSamples.LaptopShown.copy(loan = LoanSamples.LongName),
            LoanSamples.MumShown,
        )
    }
}
