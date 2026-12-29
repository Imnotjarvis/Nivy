package com.nivy.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.transactions.insights.AccountValueShown
import com.nivy.transactions.insights.LentAccountValue
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.data.model.Month
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import org.junit.runner.RunWith
import java.time.YearMonth

/**
 * An investment account's value chart, on its page and, in the largest text, in an answer under it too: in light
 * and dark, in both color modes.
 */
@RunWith(TestParameterInjector::class)
class AccountValueChartPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot an account's value over the money invested`() {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(16.dp)
            ) {
                ValueChart(points = Points)
            }
        }
    }

    @Test
    fun `snapshot a year of large amounts on a narrow phone, in large text`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(width = 720, height = 2_200).copy(fontScale = 2f))
        snapshot(theme, minimal = colors == Colors.Minimal) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ValueChart(
                    Year.map { ValuePoint(Month.fromMonthValue(it.month.monthValue), it.value, it.invested) }
                        .toImmutableList()
                )
                LentAccountValue(AccountValueShown("Broker", "EUR", Year, now = 109_600.0, putIn = 103_000.0))
            }
        }
    }

    private companion object {
        // June to November: money put in three times, and a value that dips once on the way up.
        val Points = persistentListOf(
            ValuePoint(Month.monthsList()[5], value = 5_000.0, invested = 5_000.0),
            ValuePoint(Month.monthsList()[6], value = 5_240.0, invested = 5_000.0),
            ValuePoint(Month.monthsList()[7], value = 6_180.0, invested = 6_000.0),
            ValuePoint(Month.monthsList()[8], value = 5_910.0, invested = 6_000.0),
            ValuePoint(Month.monthsList()[9], value = 7_350.0, invested = 7_000.0),
            ValuePoint(Month.monthsList()[10], value = 7_820.0, invested = 7_000.0),
        )

        // 1,000 put in a month, and a gain that shows from October on: 109,600 in the end.
        val Year = (1..12).map { month ->
            val invested = 91_000.0 + month * 1_000
            MonthValue(YearMonth.of(2026, month), invested + 1_500 + maxOf(month - 9, 0) * 1_700, invested)
        }
    }
}
