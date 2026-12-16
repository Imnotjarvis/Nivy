package com.nivy.piechart

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(TestParameterInjector::class)
class BudgetPagePaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest() {
    @Test
    fun `snapshot Budget Page`() {
        snapshot(theme) {
            BudgetPageUiTest(theme == PaparazziTheme.Dark)
        }
    }

    // 318.40 EUR spent of 300.00 EUR: its bar red, the limit a gap in it, and how much it's over.
    @Test
    fun `snapshot Budget Page over its limit`() {
        snapshot(theme) {
            BudgetPageUiTest(theme == PaparazziTheme.Dark, limit = 300.0)
        }
    }
}
