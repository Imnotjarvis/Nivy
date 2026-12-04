package com.nivy.piechart

import androidx.compose.foundation.ExperimentalFoundationApi
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

/** A month's expenses split by category or by account, with the toggle between the two. */
@RunWith(TestParameterInjector::class)
class PieChartBreakdownPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
    @TestParameter
    private val breakdown: Breakdown,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun `snapshot the expenses split by category or by account`() {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = PieChartSample.November9,
            ) {
                UI(state = PieChartSample.State.copy(breakdown = breakdown))
            }
        }
    }
}
