package com.nivy.insights

import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.unit.dp
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.insights.scene.sampleChat
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountPrivacy
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test

/**
 * Insights' page while the app hides amounts, in light: the sample's chat of four questions, with the amounts
 * typed in them, in the answers, on the panels and of what it cost all hidden, and What's sent over it, its amounts
 * hidden under the line that says they're sent as they are. Drawn as [InsightsPaparazziTest] draws it.
 */
class InsightsHiddenPaparazziTest : PaparazziScreenshotTest(useDeviceResolution = true) {
    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
    }

    @Test
    fun `snapshot a chat with amounts hidden`() = page(
        chatState(runBlocking { sampleChat(4) }.today(), cost = 0.003),
        height = ChatPage,
    )

    @Test
    fun `snapshot what's sent with amounts hidden`() = page(pageState(showingSent = true), height = WhatsSentPage)

    // The page from its first question on, in a frame [height] pixels tall.
    private fun page(state: InsightsState, height: Int) {
        AmountPrivacy.hidden = true
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(height = height))
        snapshot(PaparazziTheme.Light) {
            WithNavigationBar(height = NavigationBar) {
                NivyPreview(timeProvider = FixedTimeProvider(InsightsSample.Now)) {
                    InsightsUi(
                        state = state,
                        lent = lentBy(),
                        onEvent = {},
                        scroll = rememberScrollState(initial = 0),
                    )
                }
            }
        }
    }

    private companion object {
        // As tall as the chat with its amounts shown.
        const val ChatPage = 7_000

        // 3,145 dp: the page with all of What's sent over it, two lines longer than with its amounts shown.
        const val WhatsSentPage = 6_290

        val NavigationBar = 48.dp
    }
}
