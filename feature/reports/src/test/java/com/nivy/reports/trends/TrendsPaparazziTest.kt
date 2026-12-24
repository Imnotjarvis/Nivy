package com.nivy.reports.trends

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

/** Trends over a year, July picked on the charts, scrolled part by part. */
@RunWith(TestParameterInjector::class)
class TrendsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
    @TestParameter
    private val part: Part,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    /** How far down, in dp, the screen is scrolled for each part: a screenful less a little each. */
    enum class Part(val scrolled: Int) {
        Top(0),
        Second(816),
        Third(1_596),
        Fourth(2_376),
        Fifth(3_156),
        Sixth(3_936),

        // As far as it goes.
        Bottom(100_000),
    }

    @Test
    fun `snapshot trends in detail`() {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = TrendsSample.November9,
            ) {
                val scrolled = with(LocalDensity.current) { part.scrolled.dp.roundToPx() }
                TrendsUi(state = TrendsSample.State, onEvent = {}, listState = rememberLazyListState(0, scrolled))
            }
        }
    }
}
