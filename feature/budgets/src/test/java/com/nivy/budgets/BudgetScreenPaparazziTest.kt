package com.nivy.budgets

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.budgets.buckets.BucketsSheet
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** The Budget tab on the sample month, before a salary is set, and the buckets' sheet: in light and dark. */
@RunWith(TestParameterInjector::class)
class BudgetScreenPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest() {
    @Test
    fun `snapshot Budget Screen`() {
        snapshot(theme) {
            BudgetScreenUiTest(theme == PaparazziTheme.Dark)
        }
    }

    @Test
    fun `snapshot before a salary is set`() {
        val state = SampleBudgetState.copy(
            split = SampleSplit.copy(salary = 0.0, setAside = 0.0),
            setAsideShare = null,
        )
        snapshot(theme) {
            BudgetScreenUiTest(theme == PaparazziTheme.Dark, state)
        }
    }

    // What's set aside as 20%, with the amount it comes to under it.
    @Test
    fun `snapshot the buckets' sheet`() {
        snapshot(theme) {
            NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT, timeProvider = SampleToday) {
                UI(state = SampleBudgetState)
                BucketsSheet(
                    id = UUID(0, 1),
                    split = SampleSplit,
                    setAsideShare = 0.2,
                    currency = "EUR",
                    dismiss = {},
                    onSave = {},
                )
            }
        }
    }
}
