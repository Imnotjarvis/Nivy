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

/** A month's expenses with a deposit left out of the statistics: said under the total. */
@RunWith(TestParameterInjector::class)
class PieChartLeftOutPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun `snapshot the expenses with what they leave out under the total`() {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = PieChartSample.November9,
            ) {
                UI(state = PieChartSample.State.copy(leftOut = 10_000.0))
            }
        }
    }
}
