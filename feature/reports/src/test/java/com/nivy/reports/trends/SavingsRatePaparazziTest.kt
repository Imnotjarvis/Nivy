package com.nivy.reports.trends

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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

/**
 * The savings rate with the chosen month in a dip, the line coming down to it from both sides and
 * the average over it: its share goes where neither crosses it. In light and dark, in both color modes.
 */
@RunWith(TestParameterInjector::class)
class SavingsRatePaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the chosen month's rate in a dip`() {
        val rates = listOf(0.30, 0.42, 0.25, 0.55, 0.08, 0.60, 0.33, 0.28, 0.40, 0.31, 0.12, 0.35)
        val months = TrendsSample.Detail.months.zip(rates) { month, rate ->
            month.copy(complete = true, full = true, income = 2_000.0, expense = 2_000.0 * (1 - rate))
        }
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = TrendsSample.November9,
            ) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = 24.dp)) {
                    SavingsRatePanel(months, monthAxis(months.map { it.period }), selected = 4, onSelect = {})
                }
            }
        }
    }
}
