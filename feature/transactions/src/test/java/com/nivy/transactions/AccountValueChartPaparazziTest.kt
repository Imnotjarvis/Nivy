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
import com.nivy.transactions.insights.AccountValueShown
import com.nivy.transactions.insights.LentAccountValue
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import org.junit.Test
import org.junit.runner.RunWith
import java.time.YearMonth

/** A year of an investment account's value in an answer, of large amounts on a narrow phone, in the largest text. */
@RunWith(TestParameterInjector::class)
class AccountValueChartPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot a year of large amounts on a narrow phone, in large text`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(width = 720, height = 1_400).copy(fontScale = 2f))
        snapshot(theme, minimal = colors == Colors.Minimal) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(vertical = 16.dp)
            ) {
                LentAccountValue(AccountValueShown("Broker", "EUR", Year, now = 109_600.0, putIn = 103_000.0))
            }
        }
    }

    private companion object {
        // 1,000 put in a month, and a gain that shows from October on: 109,600 in the end.
        val Year = (1..12).map { month ->
            val invested = 91_000.0 + month * 1_000
            MonthValue(YearMonth.of(2026, month), invested + 1_500 + maxOf(month - 9, 0) * 1_700, invested)
        }
    }
}
