package com.nivy.transactions.figure

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.navigation.FigureScreen
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The page a figure of Trends or Balance opens: a month's expenses, one category's, an average a month's
 * three months, a month's fixed costs with some still planned, and a month whose income went since. In
 * light and dark, in both color modes.
 */
@RunWith(TestParameterInjector::class)
class FigurePaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
    @TestParameter
    private val page: Page,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    enum class Page(val screen: FigureScreen, val state: FigureState) {
        Expenses(FigureSample.Expenses, FigureSample.ExpensesState),
        Category(FigureSample.OneCategory, FigureSample.OneCategoryState),
        Average(FigureSample.Average, FigureSample.AverageState),
        Fixed(FigureSample.Fixed, FigureSample.FixedState),
        Empty(FigureSample.Income, FigureSample.EmptyState),
    }

    @Test
    fun `snapshot a figure's transactions`() {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = FigureSample.November9,
            ) {
                FigureUi(screen = page.screen, state = page.state)
            }
        }
    }
}
