package com.nivy.insights

import androidx.compose.ui.unit.dp
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.insights.InsightsSettings
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountPrivacy
import org.junit.After
import org.junit.Test

/**
 * What's sent over Insights' page while the app hides amounts, in light: its amounts hidden, under the
 * line that says they're sent as they are. Drawn as [InsightsPaparazziTest] draws it.
 */
class InsightsHiddenPaparazziTest : PaparazziScreenshotTest(useDeviceResolution = true) {
    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
    }

    @Test
    fun `snapshot what's sent with amounts hidden`() {
        AmountPrivacy.hidden = true
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(height = WhatsSentPage))
        snapshot(PaparazziTheme.Light) {
            WithNavigationBar(height = NavigationBar) {
                NivyPreview(timeProvider = FixedTimeProvider(InsightsSample.Now)) {
                    InsightsUi(
                        state = InsightsState(
                            period = InsightsViewModel.DefaultPeriod,
                            payload = InsightsSample.Payload,
                            question = "",
                            before = emptyList(),
                            shows = InsightsShows.NothingAsked,
                            model = InsightsSettings.DefaultModel,
                            choosePeriod = null,
                            showingSent = true,
                        ),
                        lent = lentBy(),
                        onEvent = {},
                        bottomInset = NavigationBar,
                    )
                }
            }
        }
    }

    private companion object {
        // 3,145 dp: the page with all of What's sent over it, two lines longer than with its amounts shown.
        const val WhatsSentPage = 6_290

        val NavigationBar = 48.dp
    }
}
