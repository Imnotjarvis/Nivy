package com.nivy.balance.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.balance.BalanceSample
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.pure.data.LeftOut
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The month's spending each day with transactions left out of the statistics: a deposit paid and
 * one paid back, said under the chart, the spending's and the income's each on a line. In light and
 * dark, in both color modes.
 */
@RunWith(TestParameterInjector::class)
class SpentEachDayPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot what the month's spending and income leave out`() {
        val dark = theme == PaparazziTheme.Dark
        val detail = checkNotNull(BalanceSample.State.detail)
            .copy(leftOut = LeftOut(spending = 10_000.0, income = 10_000.0))
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = BalanceSample.November9) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = 24.dp)) {
                    SpentEachDayPanel(detail, currency = "EUR")
                }
            }
        }
    }
}
