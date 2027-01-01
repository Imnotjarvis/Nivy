package com.nivy.reports.trends

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The sample's three months ahead: as ridges, and the furthest month face on, in light and dark,
 * in both color modes; on a phone 360 dp wide, the ridges and the nearest month, its labels close.
 */
@RunWith(TestParameterInjector::class)
class TrendsAheadPaparazziTest : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the months ahead as ridges`(
        @TestParameter theme: PaparazziTheme,
        @TestParameter colors: Colors,
    ) = shot(theme, colors, picked = null)

    @Test
    fun `snapshot the furthest month face on`(
        @TestParameter theme: PaparazziTheme,
        @TestParameter colors: Colors,
    ) = shot(theme, colors, picked = ForecastMonths - 1)

    @Test
    fun `snapshot the months ahead as ridges on a narrow phone`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = NarrowWidth))
        shot(PaparazziTheme.Dark, Colors.Default, picked = null)
    }

    @Test
    fun `snapshot the nearest month face on a narrow phone`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = NarrowWidth))
        shot(PaparazziTheme.Dark, Colors.Default, picked = 0)
    }

    private fun shot(theme: PaparazziTheme, colors: Colors, picked: Int?) =
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = TrendsSample.November9,
            ) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = 24.dp)) {
                    AheadSample(picked)
                }
            }
        }
}

/** The sample's months ahead, the [picked] month face on or none, the target where it starts. */
@Composable
internal fun AheadSample(picked: Int?, onPick: (Int?) -> Unit = {}) {
    val detail = TrendsSample.Detail
    val outlook = checkNotNull(detail.outlook)
    AheadPanel(
        outlook = outlook,
        ahead = detail.months.last().month.plusMonths(1).months(outlook.spread.size),
        currency = "EUR",
        picked = picked,
        target = defaultTarget(outlook.months.first().likely),
        onPick = onPick,
        onTarget = {},
    )
}

// A phone 360 dp wide, at the Pixel 6 Pro's 3.5 px a dp.
private const val NarrowWidth = 1260
