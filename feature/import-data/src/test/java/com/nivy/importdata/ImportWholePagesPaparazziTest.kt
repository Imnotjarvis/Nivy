package com.nivy.importdata

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import com.nivy.importdata.csv.CSVPage
import com.nivy.importdata.csv.SampleFile
import com.nivy.importdata.csvimport.flow.ImportResultUI
import com.nivy.importdata.csvimport.flow.SampleCashewImport
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import org.junit.Test

/**
 * The import's long pages whole: the CSV file's, and that one and Cashew's result on a phone 360 dp
 * wide in text half as large again, where every name and value keeps its room. Drawn at 2 pixels a dp,
 * in frames as tall as the pages.
 */
class ImportWholePagesPaparazziTest : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {

    @Test
    fun `snapshot the whole CSV page`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(height = 2_700))
        page { CSVPage(SampleFile.state(), launchedFromOnboarding = false, onEvent = {}) }
    }

    @Test
    fun `snapshot the whole CSV page in large text on a phone 360 dp wide`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = narrowLarge(height = 4_000))
        page { CSVPage(SampleFile.state(), launchedFromOnboarding = false, onEvent = {}) }
    }

    @Test
    fun `snapshot a whole Cashew result in large text on a phone 360 dp wide`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = narrowLarge(height = 2_700))
        page {
            ImportResultUI(
                result = SampleCashewImport.result,
                launchedFromOnboarding = false,
                cashew = SampleCashewImport,
                onFinish = {},
            )
        }
    }

    private fun page(content: @Composable BoxWithConstraintsScope.() -> Unit) =
        snapshot(PaparazziTheme.Light) { NivyPreview(content = content) }

    private fun narrowLarge(height: Int) = phoneAt2x(width = 720, height = height).copy(fontScale = 1.5f)
}
