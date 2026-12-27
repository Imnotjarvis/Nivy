package com.nivy.reports.trends

import androidx.compose.runtime.Composable
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PanelsFrame
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.period
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import org.junit.runner.RunWith
import java.time.YearMonth

/**
 * The net worth's chart on a narrow phone, over a year, from the end of the month before it; since the first
 * month there is, whose date under the chart gives way to the January near it; and with nothing ahead and no
 * consumer prices, its line alone. Its keys are side by side under the title in all of them, so the chart
 * stays where it is. In light and dark, in both color modes. In larger text, the last key goes on a line of
 * its own; in the largest, with nothing ahead, the bubble's lines wrap, the chart is taller for it, and the
 * months' names are initials over six months too. Over three months, which aren't adjusted, with the first of
 * them picked: it moved from the end of the one before.
 */
@RunWith(TestParameterInjector::class)
class NetWorthPanelPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the net worth's chart on a narrow phone`() =
        panels(phoneAt2x(width = 720, height = 2_792), 7, Year, SinceMarch, LineAlone)

    @Test
    fun `snapshot the net worth's chart in larger text`() =
        panels(phoneAt2x(width = 720, height = 1_280).copy(fontScale = 1.3f), 7, SinceMarch)

    @Test
    fun `snapshot the net worth's chart in the largest text`() =
        panels(phoneAt2x(width = 720, height = 1_910).copy(fontScale = 2f), 5, AdjustedYear, SixMonths)

    @Test
    fun `snapshot the first of three months on a narrow phone`() =
        panels(phoneAt2x(width = 720, height = 1_060), 0, ThreeMonths)

    private fun panels(phone: DeviceConfig, selected: Int, vararg details: TrendsDetail) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phone)
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = TrendsSample.November9,
            ) {
                val panels = details.map<_, @Composable () -> Unit> { detail ->
                    {
                        NetWorthPanel(detail, selected = selected, currency = "EUR", onSelect = {})
                    }
                }
                PanelsFrame(panels)
            }
        }
    }

    private companion object {
        val Year = TrendsSample.Detail
        val LineAlone = Year.copy(outlook = null, adjustedNetWorth = null)
        val AdjustedYear = Year.copy(outlook = null)
        val SixMonths = TrendsSample.State.over(TrendsRange.SixMonths).detail!!.copy(outlook = null)
        val ThreeMonths = TrendsSample.State.over(TrendsRange.ThreeMonths).detail!!

        // From March 2024 on: before the year's months, 21 that each add 150.00 EUR.
        val SinceMarch = run {
            val first = Year.months.first()
            val before = (21 downTo 1).map { ago ->
                first.copy(
                    period = YearMonth.of(2025, 12).minusMonths(ago.toLong()).period(),
                    netWorth = first.netWorth - 150.0 * ago,
                )
            }
            val months = before + Year.months
            Year.copy(
                range = TrendsRange.All,
                months = months.toImmutableList(),
                start = null,
                adjustedNetWorth = AdjustedNetWorth(
                    pricesOf = months.first().period.yearMonth(),
                    values = months.mapIndexed { index, month -> month.netWorth * (1 - 0.002 * index) }
                        .toImmutableList(),
                ),
            )
        }
    }
}
