package com.nivy.piechart

import androidx.compose.foundation.ExperimentalFoundationApi
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.nivy.base.model.Theme
import com.nivy.design.system.NivyMaterial3Theme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Locale

/**
 * The pie chart on a phone 360 dp wide, as many are, on the months with the longest labels: this
 * year's September, and a September of another year, which the bar writes with its year. The label,
 * its arrows and "This month" keep their room. Drawn at twice the size of a dp.
 */
class PieChartNarrowPaparazziTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(
            screenWidth = 720,
            screenHeight = 1600,
            xdpi = 320,
            ydpi = 320,
            density = Density.XHIGH,
        ),
        showSystemUi = false,
        useDeviceResolution = true,
        maxPercentDifference = 0.005,
    )

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `snapshot September of this year on a narrow phone`() {
        snapshot(TimePeriod(month = Month.fromMonthValue(9), year = 2026))
    }

    @Test
    fun `snapshot September 2023 on a narrow phone`() {
        snapshot(TimePeriod(month = Month.fromMonthValue(9), year = 2023))
    }

    // The sample's expenses as [period]'s, seen on November 9, 2026.
    @OptIn(ExperimentalFoundationApi::class)
    private fun snapshot(period: TimePeriod) {
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = false, isTrueBlack = false) {
                NivyPreview(Theme.LIGHT, timeProvider = PieChartSample.November9) {
                    UI(state = PieChartSample.State.copy(period = period, contentPeriod = period))
                }
            }
        }
    }
}
