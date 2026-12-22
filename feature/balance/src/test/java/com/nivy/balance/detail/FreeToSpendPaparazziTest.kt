package com.nivy.balance.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.balance.BalanceSample
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith
import java.time.YearMonth

/**
 * The spending money left where it counts what earlier months went over: 100 euros in October, then
 * more than the month has left, over months in two years. In light and dark, in both color modes.
 */
@RunWith(TestParameterInjector::class)
class FreeToSpendPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the spending money left, less what earlier months went over`() {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = BalanceSample.November9) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    LessOver(100.0, since = YearMonth.of(2026, 10))
                    LessOver(1_234.56, since = YearMonth.of(2025, 11))
                }
            }
        }
    }

    // The sample month's panel, less what the months from [since] to October went [over].
    @Composable
    private fun LessOver(over: Double, since: YearMonth) {
        val detail = checkNotNull(BalanceSample.State.detail)
        val month = checkNotNull(detail.freeToSpend)
        val left = month.left - over
        FreeToSpendPanel(
            free = month.copy(
                perDay = left / month.daysLeft,
                left = left,
                over = EarlierOver(over, first = since, last = YearMonth.of(2026, 10)),
            ),
            currency = "EUR",
            outlook = detail.outlook?.let { it.copy(left = it.left?.plus(-over)?.takeIf { left > 0 }) },
            lastDay = detail.days.last(),
        )
    }
}
