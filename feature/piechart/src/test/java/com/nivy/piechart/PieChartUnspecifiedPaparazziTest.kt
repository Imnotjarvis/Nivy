package com.nivy.piechart

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith

/** A month's expenses, some without a category: Unspecified's slice is grey, on a page with one account. */
@RunWith(TestParameterInjector::class)
class PieChartUnspecifiedPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the expenses with some without a category`() {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = PieChartSample.November9,
            ) {
                UI(
                    state = PieChartSample.State.copy(
                        categoryAmounts = persistentListOf(
                            CategoryAmount(category = PieChartSample.Groceries, amount = 520.0),
                            CategoryAmount(category = PieChartSample.EatingOut, amount = 380.0),
                            CategoryAmount(category = null, amount = 230.0, isCategoryUnspecified = true),
                            CategoryAmount(category = PieChartSample.Bills, amount = 120.0),
                        ),
                        showBreakdownToggle = false,
                    )
                )
            }
        }
    }
}
