package com.nivy.wallet.ui.theme.wallet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.IntervalType
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDateTime

/**
 * The bar of the period a page shows, on December 28, 2026, on a phone 360 dp wide, one above the
 * other: this month, the only one without a ×; this year's September, whose name is the longest, and
 * another year's; the last 12 months; June to November; and, with months that start on the 25th, this
 * year's September, another's, whose days have no room beside the calendar, and this month, which goes on
 * into another year. In light and dark, in both color modes, and in larger text. Drawn at twice the size
 * of a dp.
 */
@RunWith(TestParameterInjector::class)
class PeriodSelectorPaparazziTest : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    // Text this many times its size, and a phone tall enough for the bars with it.
    enum class LargerText(val times: Float, val height: Int) {
        Larger(times = 1.3f, height = 1_300),
        Largest(times = 2f, height = 2_200),
    }

    @Test
    fun `snapshot the bar's periods`(@TestParameter theme: PaparazziTheme, @TestParameter colors: Colors) {
        paparazzi.unsafeUpdateConfig(deviceConfig = narrowPhone(height = 1_100))
        snapshot(theme, minimal = colors == Colors.Minimal) { Bars(theme) }
    }

    @Test
    fun `snapshot the bar's periods in larger text`(@TestParameter text: LargerText) {
        paparazzi.unsafeUpdateConfig(deviceConfig = narrowPhone(text.height, textSize = text.times))
        snapshot(PaparazziTheme.Light) { Bars(PaparazziTheme.Light) }
    }

    @Composable
    private fun Bars(theme: PaparazziTheme) {
        NivyPreview(
            theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
            timeProvider = December28,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Bar(TimePeriod(month = Month.fromMonthValue(12), year = 2026))
                Bar(TimePeriod(month = Month.fromMonthValue(9), year = 2026))
                Bar(TimePeriod(month = Month.fromMonthValue(9), year = 2023))
                Bar(TimePeriod(lastNRange = LastNTimeRange(periodN = 12, periodType = IntervalType.MONTH)))
                Bar(TimePeriod(fromToRange = JuneToNovember))
                val from25th = remember { PeriodState(December28).apply { setStartDayOfMonth(25) } }
                CompositionLocalProvider(LocalPeriodState provides from25th) {
                    Bar(TimePeriod(month = Month.fromMonthValue(9), year = 2026))
                    Bar(TimePeriod(month = Month.fromMonthValue(9), year = 2023))
                    Bar(TimePeriod(month = Month.fromMonthValue(12), year = 2026))
                }
            }
        }
    }

    @Composable
    private fun Bar(period: TimePeriod) {
        PeriodSelector(
            period = period,
            onPreviousMonth = {},
            onNextMonth = {},
            onShowChoosePeriodModal = {},
            onThisMonth = backToThisMonth(period) {},
        )
    }

    private companion object {
        val December28 = FixedTimeProvider(LocalDateTime.of(2026, 12, 28, 15, 5))
        val JuneToNovember = FromToTimeRange(
            from = Instant.parse("2026-06-01T00:00:00Z"),
            to = Instant.parse("2026-11-30T23:59:59Z"),
        )

        fun narrowPhone(height: Int, textSize: Float = 1f) =
            phoneAt2x(width = 720, height = height).copy(fontScale = textSize)
    }
}
