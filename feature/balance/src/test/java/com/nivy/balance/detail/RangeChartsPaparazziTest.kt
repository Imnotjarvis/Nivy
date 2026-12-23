package com.nivy.balance.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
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
import java.time.LocalDate

/**
 * The Balance page's charts over a range rather than a month: a year's, a month a point, and
 * three months', a day a point, labeled by their dates. In light and dark.
 */
@RunWith(TestParameterInjector::class)
class RangeChartsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val range: Range,
) : PaparazziScreenshotTest() {
    enum class Range(val first: LocalDate, val last: LocalDate) {
        Year(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)),
        ThreeMonths(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 11, 30)),
    }

    @Test
    fun `snapshot the charts of a range`() {
        val dark = theme == PaparazziTheme.Dark
        val detail = BalanceSample.range(range.first, range.last)
        snapshot(theme) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = BalanceSample.November9) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = 24.dp)) {
                    DayByDayPanel(detail, currency = "EUR")
                    Spacer(Modifier.height(16.dp))
                    SpentEachDayPanel(detail, "EUR", detail.links(range.name), picked = null, onPick = {})
                }
            }
        }
    }
}
