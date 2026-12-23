package com.nivy.piechart

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

/** A month with nothing spent: neither the toggle nor a panel, but that there's nothing. */
@RunWith(TestParameterInjector::class)
class PieChartEmptyPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot a month without expenses`() {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = PieChartSample.November9,
            ) {
                UI(state = PieChartSample.NothingSpent)
            }
        }
    }
}
