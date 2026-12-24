package com.nivy.reports.trends

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountPrivacy
import org.junit.After
import org.junit.Test

/**
 * Trends while amounts are hidden, in light: scrolled to its months ahead, the ridges without the target's
 * amount or those under them; and the furthest month face on, without its low, middle and high ones. Each
 * chart is as tall as while they show.
 */
class TrendsHiddenPaparazziTest : PaparazziScreenshotTest() {
    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
    }

    @Test
    fun `snapshot the months ahead with their amounts hidden`() = hidden {
        val scrolled = with(LocalDensity.current) { MonthsAhead.roundToPx() }
        TrendsUi(state = TrendsSample.State, onEvent = {}, listState = rememberLazyListState(0, scrolled))
    }

    @Test
    fun `snapshot the furthest month face on with its amounts hidden`() = hidden {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = 24.dp)) {
            AheadSample(picked = ForecastMonths - 1)
        }
    }

    private fun hidden(content: @Composable () -> Unit) {
        AmountPrivacy.hidden = true
        snapshot(PaparazziTheme.Light) {
            NivyPreview(timeProvider = TrendsSample.November9) { content() }
        }
    }

    private companion object {
        // How far down the page is scrolled: to the panel's title.
        val MonthsAhead = 756.dp
    }
}
