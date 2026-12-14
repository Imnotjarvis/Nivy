package com.nivy.report

import androidx.compose.foundation.ExperimentalFoundationApi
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
 * scope wraps, with a filter that matched nothing, and before any filter.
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

    @OptIn(ExperimentalFoundationApi::class)
    private fun page(state: ReportScreenState) = snapshot(theme) {
        NivyPreview(
            theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
            timeProvider = ReportSample.December14,
        ) {
            UI(state = state)
        }
    }
}
