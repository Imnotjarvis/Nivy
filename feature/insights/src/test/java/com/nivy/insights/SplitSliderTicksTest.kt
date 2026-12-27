package com.nivy.insights

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.nivy.ui.testing.FingerTest
import com.nivy.insights.answer.nivys
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The phone's ticks under a finger on the salary split's slider, open on the 40% the sample's question asked. */
class SplitSliderTicksTest : FingerTest() {
    @Test
    fun `each share the slider stops at ticks`() {
        // given: a stop every 5%, from 0% to 50%
        val panel = InsightsSample.Answer.nivys.first { it.split != null }

        // when: from 40% to 0%
        touch({
            NivyPreview {
                SplitSliderPanel(
                    split = checkNotNull(panel.split),
                    rate = checkNotNull(panel.rate),
                    currency = InsightsSample.Payload.currency,
                    splitStop = rememberSplitStop(),
                )
            }
        }) { listOf(part(Slider).at(0.8f), part(Slider).at(0f)) }

        // then
        felt shouldBe List(8) { HapticFeedbackType.SegmentTick }
    }

    private companion object {
        const val Slider = "Share of the salary set aside"
    }
}
