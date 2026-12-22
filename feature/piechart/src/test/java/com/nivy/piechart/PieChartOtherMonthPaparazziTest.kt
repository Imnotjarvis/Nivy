package com.nivy.piechart

import androidx.compose.foundation.ExperimentalFoundationApi
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime

/** Last month's expenses, seen in December: the month's bar, with the × back to this month. */
@RunWith(TestParameterInjector::class)
class PieChartOtherMonthPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun `snapshot a month that isn't this month`() {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT, timeProvider = December9) {
                UI(state = PieChartSample.State)
            }
        }
    }
}

// December 9, 2026, noon, in UTC: the sample's November is last month.
private val December9 = FixedTimeProvider(LocalDateTime.of(2026, 12, 9, 12, 0))
