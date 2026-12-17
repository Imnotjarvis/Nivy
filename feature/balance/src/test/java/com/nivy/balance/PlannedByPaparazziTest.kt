package com.nivy.balance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * The balance after planned payments with what's planned by the month's last day under it: more
 * going out than coming in, with its minus; more coming in, with its plus; and less than half a
 * cent, which would read 0.00, as nothing planned. In light and dark, in both color modes.
 */
@RunWith(TestParameterInjector::class)
class PlannedByPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot what's planned by the month's end going out, coming in and nothing`() {
        val dark = theme == PaparazziTheme.Dark
        val current = BalanceSample.State.currentBalance
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = BalanceSample.November9) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(top = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(32.dp),
                ) {
                    listOf(-688.54, 1_250.0, -0.004).forEach { planned ->
                        BalanceAfterPlannedPayments(
                            currency = "EUR",
                            plannedPaymentsAmount = planned,
                            balanceAfterPlannedPayments = current + planned,
                            plannedBy = LocalDate.of(2026, 11, 30),
                        )
                    }
                }
            }
        }
    }
}
