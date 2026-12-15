package com.nivy.planned.list

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime

/** The planned payments with none planned yet. */
@RunWith(TestParameterInjector::class)
class NoPlannedPaymentsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest() {
    @Test
    fun `snapshot no planned payments`() = snapshot(theme) {
        NivyPreview(
            theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
            timeProvider = FixedTimeProvider(LocalDateTime.of(2026, 11, 16, 12, 0)),
        ) {
            UI(
                state = PlannedPaymentsScreenState(
                    currency = "EUR",
                    categories = persistentListOf(),
                    accounts = persistentListOf(),
                    oneTimePlannedPayment = persistentListOf(),
                    oneTimeIncome = 0.0,
                    oneTimeExpenses = 0.0,
                    recurringPlannedPayment = persistentListOf(),
                    recurringIncome = 0.0,
                    recurringExpenses = 0.0,
                    isOneTimePaymentsExpanded = true,
                    isRecurringPaymentsExpanded = true,
                ),
            )
        }
    }
}
