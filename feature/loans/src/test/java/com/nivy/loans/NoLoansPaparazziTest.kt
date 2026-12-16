package com.nivy.loans

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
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
                    totalOwe = 0.0,
                    totalOwed = 0.0,
                    oweCount = 0,
                    owedCount = 0,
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
                    totalOwe = 0.0,
                    totalOwed = 0.0,
                    oweCount = 0,
                    owedCount = 0,
                ),
            )
        }
    }

    @Test
    fun `snapshot none paid back yet`() = snapshot(theme) {
        NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
            UI(
                state = sampleLoanScreenState().copy(completedLoans = persistentListOf()),
            )
        }
    }
}
