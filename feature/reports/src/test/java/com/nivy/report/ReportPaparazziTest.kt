package com.nivy.report

import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.reports.ReportScreenState
import com.nivy.reports.UI
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Reports page on December 14, 2026: with results under what they cover, narrowed until its
 * scope wraps, with a filter that matched nothing, and before any filter. Then with a transfer
 * among the results, left out of the totals and counted in them, and counted on a phone 360 dp
 * wide. Then with one category, whose months alone are left to compare.
 */
@RunWith(TestParameterInjector::class)
class ReportPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest() {
    @Test
    fun `snapshot Report Screen`() = page(ReportSample.Results)

    @Test
    fun `snapshot Report Screen with a scope that wraps`() = page(ReportSample.Narrowed)

    @Test
    fun `snapshot Report Screen no matches`() = page(ReportSample.NoMatches)

    @Test
    fun `snapshot Report Screen no filter`() = page(ReportSample.NoFilter)

    @Test
    fun `snapshot Report Screen with transfers in it`() = page(ReportSample.WithTransfer)

    @Test
    fun `snapshot Report Screen with transfers counted`() = page(ReportSample.TransfersCounted)

    @Test
    fun `snapshot Report Screen with transfers on a narrow phone`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone)
        page(ReportSample.TransfersCounted)
    }

    @Test
    fun `snapshot Report Screen with one category`() = page(ReportSample.OneCategory)

    private fun page(state: ReportScreenState) = snapshot(theme) {
        NivyPreview(
            theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
            timeProvider = ReportSample.December14,
        ) {
            UI(state = state)
        }
    }

    private companion object {
        // 360 dp wide at the Pixel 6 Pro's density, 3.5 pixels a dp.
        val NarrowPhone = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260)
    }
}
