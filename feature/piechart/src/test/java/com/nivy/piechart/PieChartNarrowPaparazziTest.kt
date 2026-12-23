package com.nivy.piechart

import app.cash.paparazzi.Paparazzi
import com.nivy.base.model.Theme
import com.nivy.design.system.NivyMaterial3Theme
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.previewCategory
import kotlinx.collections.immutable.persistentListOf
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.YearMonth
import java.util.Locale

/**
 * Expenses on a phone 360 dp wide, as many are: on the months with the longest labels, this year's
 * September, and a September of another year, which the bar writes with its year, where the label, its ×
 * and the arrows keep their room; and in large text with long category names, which wrap, or give their
 * line up to the figures, and are never cut. Drawn at twice the size of a dp.
 */
class PieChartNarrowPaparazziTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = phoneAt2x(width = 720, height = 1600),
        showSystemUi = false,
        useDeviceResolution = true,
        maxPercentDifference = 0.005,
    )

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `snapshot September of this year on a narrow phone`() = snapshot(september(2026))

    @Test
    fun `snapshot September 2023 on a narrow phone`() = snapshot(september(2023))

    @Test
    fun `snapshot long category names in large text on a narrow phone`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(width = 720, height = 1960).copy(fontScale = 1.5f))
        snapshot(
            PieChartSample.State.copy(
                totalAmount = 12_580.0,
                categoryAmounts = persistentListOf(
                    CategoryAmount(category = Renovation, amount = 11_520.0),
                    CategoryAmount(category = Insurance, amount = 640.0),
                    CategoryAmount(category = PieChartSample.EatingOut, amount = 420.0),
                ),
            )
        )
    }

    // The sample's expenses as a September's, finished, against its August.
    private fun september(year: Int) = TimePeriod(month = Month.fromMonthValue(9), year = year).let {
        PieChartSample.State.copy(
            period = it,
            contentPeriod = it,
            change = ChangeFromBefore(86.0, month = YearMonth.of(year, 8), sameDay = null),
        )
    }

    // [state], seen on November 9, 2026.
    private fun snapshot(state: PieChartStatisticState) {
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = false) {
                NivyPreview(Theme.LIGHT, timeProvider = PieChartSample.November9) {
                    UI(state = state)
                }
            }
        }
    }

    private companion object {
        val Renovation = previewCategory("Kitchen and bathroom renovation", Palette.Orange, "house")
        val Insurance = previewCategory("Health, home and travel insurance", Palette.Blue, "insurance")
    }
}
