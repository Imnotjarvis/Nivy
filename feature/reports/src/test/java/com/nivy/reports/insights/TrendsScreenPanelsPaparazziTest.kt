package com.nivy.reports.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.android.resources.Density
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.data.insights.PanelKind
import com.nivy.reports.trends.TrendsSample
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The panels Trends lends an answer, each drawn from what the answer keeps of it, under each other as an
 * answer has them: all six on the sample's year, as of November 9, 2026; and in their other states, the
 * net worth over 3 months with no forecast, and since June 2024 in dollars, the accounts with nothing
 * owed, and one category that rises steadily. In light and dark, in both color modes, drawn at twice the
 * size of a dp on a phone as wide as a Pixel 6 Pro, in frames as tall as the panels are.
 */
@RunWith(TestParameterInjector::class)
class TrendsScreenPanelsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the panels Trends lends an answer`() =
        panels(height = AllSix, drawn = runBlocking { TrendsSample.Detail.lent() })

    @Test
    fun `snapshot the panels Trends lends in their other states`() = panels(
        height = OtherStates,
        drawn = runBlocking {
            LentSample.ThreeMonths.lent(PanelKind.Line) +
                LentSample.SinceJune2024.lent(PanelKind.Line, currency = "USD") +
                LentSample.NothingOwed.lent(PanelKind.StackedArea) +
                LentSample.OneRise.lent(PanelKind.Shift)
        },
    )

    // The panels 16 dp apart, and as far from the frame's top and the navigation bar.
    private fun panels(height: Int, drawn: List<@Composable () -> Unit>) {
        paparazzi.unsafeUpdateConfig(deviceConfig = Phone.copy(screenHeight = height))
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = TrendsSample.November9,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    drawn.forEach { it() }
                }
            }
        }
    }

    private companion object {
        // A Pixel 6 Pro's screen, 411 by 891 dp, at 2 pixels a dp.
        val Phone = DeviceConfig.PIXEL_6_PRO.copy(
            screenWidth = 822,
            screenHeight = 1_782,
            xdpi = 320,
            ydpi = 320,
            density = Density.XHIGH,
        )

        // 2,244 dp: all six panels, 16 dp under the frame's top and 16 dp over the navigation bar.
        const val AllSix = 4_488

        // 1,370 dp: the four in their other states.
        const val OtherStates = 2_740
    }
}
