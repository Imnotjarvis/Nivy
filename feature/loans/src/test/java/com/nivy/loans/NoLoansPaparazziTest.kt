package com.nivy.loans

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.loans.loan.LoanTab
import com.nivy.loans.loan.UI
import com.nivy.loans.loan.sampleLoanScreenState
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith

/** The loans with none at all, with none paid back yet, and with every one paid back. */
@RunWith(TestParameterInjector::class)
class NoLoansPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest() {
    @Test
    fun `snapshot no loans`() = snapshot(theme) {
        NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
            UI(
                state = sampleLoanScreenState().copy(
                    pendingLoans = persistentListOf(),
                    completedLoans = persistentListOf(),
                    totalOweAmount = "",
                    totalOwedAmount = "",
                ),
            )
        }
    }

    @Test
    fun `snapshot every loan paid back`() = snapshot(theme) {
        NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
            UI(
                state = sampleLoanScreenState().copy(
                    pendingLoans = persistentListOf(),
                    totalOweAmount = "",
                    totalOwedAmount = "",
                ),
            )
        }
    }

    @Test
    fun `snapshot no completed loans`() = snapshot(theme) {
        NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
            UI(
                state = sampleLoanScreenState().copy(
                    selectedTab = LoanTab.COMPLETED,
                    completedLoans = persistentListOf(),
                ),
            )
        }
    }
}
