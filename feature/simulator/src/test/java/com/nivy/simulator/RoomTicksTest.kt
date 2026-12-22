package com.nivy.simulator

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The phone's ticks under a finger on What if's price line, at the amounts written under it. */
class RoomTicksTest : FingerTest() {
    // From nothing to 1,000, a stop every 10, an amount written every 250.
    private val scale = RoomScale(from = 0.0, step = 10.0, stops = 100, labelStep = 250.0)

    @Test
    fun `along the line, each amount written under it ticks, not every price`() {
        // given
        val held = mutableListOf<Double?>()

        // when: from 100 to 900
        touch({
            NivyPreview {
                Box(Modifier.testTag(Chart)) {
                    RoomChart(
                        risks = scale.values.map { it / 10 },
                        scale = scale,
                        marked = null,
                        onHold = { held += it },
                    )
                }
            }
        }) { listOf(part(Chart).at(0.1f), part(Chart).at(0.9f)) }

        // then: 250, 500 and 750
        held.first() shouldBe 100.0
        held[held.lastIndex - 1] shouldBe 900.0
        felt shouldBe List(3) { HapticFeedbackType.SegmentFrequentTick }
    }

    @Test
    fun `a price counts the amounts written up to it, itself among them`() {
        // given: from a down payment of 300, a stop every 0.1, which adds up a hair under a whole amount
        val fine = RoomScale(from = 300.0, step = 0.1, stops = 5_000, labelStep = 250.0)

        // then
        listOf(0, 24, 25, 49, 50, 100).map(scale::labelsUpTo) shouldBe listOf(0, 0, 1, 1, 2, 4)
        listOf(0, 1_999, 2_000, 4_499, 4_500).map(fine::labelsUpTo) shouldBe listOf(1, 1, 2, 2, 3)
    }

    private companion object {
        const val Chart = "chart"
    }
}
