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

    // Its bar from edge to edge under a line, as the settings can choose.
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

    // One floating block, its two tabs named, the selected one the half in its tint.
    @Test
    fun `snapshot loans with the island bar`() {
        AppBottomBar.style = BottomBarStyle.ISLAND
        try {
            snapshot(theme) {
                LoanScreenUiTest(theme == PaparazziTheme.Dark)
            }
        } finally {
            AppBottomBar.style = BottomBarStyle.PILL
        }
    }
}
