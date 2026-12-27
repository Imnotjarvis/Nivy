package com.nivy.reports.trends

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.NarrowPhone
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The net worth over how it changed, on a narrow phone: over a year; by six digits since a September, the
 * widest first month, where both changes still have a line each; down; and over three months, which aren't
 * adjusted. In light and dark, in both color modes. In larger text, one change goes under the other.
 */
@RunWith(TestParameterInjector::class)
class NetWorthSummaryPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(showSystemUi = false) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the net worth and its changes on a narrow phone`() = narrow {
        Summaries(Sample, sinceSeptember(), Fell, ThreeMonths)
    }

    @Test
    fun `snapshot the net worth and its changes in larger text`() = narrow(fontScale = 1.3f) {
        Summaries(Sample, Fell)
    }

    private fun narrow(fontScale: Float = 1f, content: @Composable () -> Unit) {
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone.copy(fontScale = fontScale))
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = TrendsSample.November9,
            ) {
                content()
            }
        }
    }

    @Composable
    private fun Summaries(vararg details: TrendsDetail) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(top = 24.dp),
        ) {
            details.forEach { detail ->
                NetWorthSummary(detail, currency = "EUR")
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    private companion object {
        val Sample = TrendsSample.Detail
        val ThreeMonths = TrendsSample.State.over(TrendsRange.ThreeMonths).detail!!

        // What a year's net worth is adjusted by, over the sample's months.
        val Adjusted = Sample.adjustedNetWorth!!
        val Factors = Sample.months.zip(Adjusted.values) { month, worth -> worth / month.netWorth }

        // The year the other way round: from the most the net worth was to the least.
        val Fell = run {
            val worth = (listOf(Sample.start!!.netWorth) + Sample.months.map { it.netWorth }).reversed()
            Sample.copy(
                months = Sample.months.zip(worth.drop(1)) { month, other -> month.copy(netWorth = other) }
                    .toImmutableList(),
                start = Sample.start.copy(netWorth = worth.first()),
                adjustedNetWorth = Adjusted.copy(
                    values = worth.drop(1).zip(Factors) { other, factor -> other * factor }.toImmutableList(),
                ),
            )
        }

        // 24 times as much, since September 2023, which it's measured from the end of.
        fun sinceSeptember(): TrendsDetail {
            val september = TimePeriod(month = Month.fromMonthValue(9), year = 2023)
            return Sample.copy(
                range = TrendsRange.All,
                months = Sample.months.mapIndexed { index, month ->
                    month.copy(
                        netWorth = month.netWorth * 24,
                        period = if (index == 0) september else month.period,
                    )
                }.toImmutableList(),
                start = null,
                adjustedNetWorth = AdjustedNetWorth(
                    pricesOf = september.yearMonth(),
                    values = Adjusted.values.map { it * 24 / Factors.first() }.toImmutableList(),
                ),
            )
        }
    }
}
