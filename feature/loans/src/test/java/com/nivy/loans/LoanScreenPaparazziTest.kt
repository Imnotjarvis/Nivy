package com.nivy.loans

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.BottomBarStyle
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.loans.loan.LoanScreenUiTest
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(TestParameterInjector::class)
class LoanScreenPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest() {
    @Test
    fun `snapshot loanScreen composable`() {
        snapshot(theme) {
            LoanScreenUiTest(theme == PaparazziTheme.Dark)
        }
    }

    // With the classic bar chosen in the settings: its bar, back and Add loan, stays as it is, as
    // Planned payments' and Categories' do.
    @Test
    fun `snapshot loans with the classic bar`() {
        AppBottomBar.style = BottomBarStyle.CLASSIC
        try {
            snapshot(theme) {
                LoanScreenUiTest(theme == PaparazziTheme.Dark)
            }
        } finally {
            AppBottomBar.style = BottomBarStyle.PILL
        }
    }
}
