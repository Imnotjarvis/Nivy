package com.nivy.insights

import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.unit.dp
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.insights.scene.sampleChat
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AppNumberFormat
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test

/**
 * Insights' page with a decimal comma chosen, in light: the sample's chat of four questions from the first on,
 * each number of it but those typed in the questions with a comma. Drawn as [InsightsPaparazziTest] draws it.
 */
class InsightsFormatPaparazziTest : PaparazziScreenshotTest(useDeviceResolution = true) {
    @After
    fun restoreFormat() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    @Test
    fun `snapshot a chat with a decimal comma`() {
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(height = ChatPage))
        snapshot(PaparazziTheme.Light) {
            WithNavigationBar(height = 48.dp) {
                NivyPreview(timeProvider = FixedTimeProvider(InsightsSample.Now)) {
                    InsightsUi(
                        state = chatState(runBlocking { sampleChat(4) }.today(), cost = 0.003),
                        lent = lentBy(),
                        onEvent = {},
                        scroll = rememberScrollState(initial = 0),
                    )
                }
            }
        }
    }

    private companion object {
        // As tall as the chat with a decimal point.
        const val ChatPage = 7_000
    }
}
