package com.nivy.transactions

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
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.transactions.PageSample.AccountChart
import com.nivy.transactions.PageSample.November
import com.nivy.transactions.PageSample.Today24
import com.nivy.transactions.PageSample.nov
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * An account's and a category's chart of the period, and a page with it folded under the period's
 * switcher: in light and dark, in both color modes.
 */
@RunWith(TestParameterInjector::class)
class PeriodChartPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot an account's income and expenses added up to today`() = panel(AccountChart)

    @Test
    fun `snapshot a category's spending added up over the month before's`() = panel(CategoryChart)

    @Test
    fun `snapshot a page with its chart folded under the period's switcher`() {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = Today24) {
                NivyMaterial3Preview(dark) {
                    SamplePage(PageSample.State)
                }
            }
        }
    }

    private fun panel(chart: PeriodChart) {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = Today24) {
                NivyMaterial3Preview(dark) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(vertical = 16.dp)
                    ) {
                        PeriodChartPanel(
                            chart = chart,
                            period = November,
                            currency = "EUR",
                            expanded = true,
                            onExpandedChange = {},
                        )
                    }
                }
            }
        }
    }

    private companion object {
        // Restaurants in November, to the 24th, over October.
        val CategoryChart = categoryChart(
            days = nov(1)..nov(30),
            today = nov(24),
            flows = listOf(18.0 to 2, 32.5 to 5, 12.5 to 9, 22.4 to 13, 64.0 to 15, 15.8 to 19, 47.5 to 22, 3.8 to 24)
                .map { (amount, day) -> Flow(nov(day), expense = amount) },
            before = (oct(1)..oct(31)) to
                listOf(25.0 to 3, 41.5 to 8, 18.2 to 11, 55.0 to 17, 12.0 to 20, 38.4 to 24, 22.0 to 26, 41.8 to 31)
                    .map { (amount, day) -> Flow(oct(day), expense = amount) },
        )!!

        fun oct(day: Int): LocalDate = LocalDate.of(2026, 10, day)
    }
}
