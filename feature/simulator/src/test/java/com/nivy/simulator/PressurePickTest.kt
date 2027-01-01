package com.nivy.simulator

import androidx.compose.runtime.Composable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.Test

/** A finger on What if's month by month, over six months, the fifth picked. */
class PressurePickTest : FingerTest() {
    private val picked = mutableListOf<Int>()

    @Test
    fun `a tap picks the month it's on`() {
        // when
        touch({ Months() }) { listOf(month(0)) }

        // then
        picked shouldBe listOf(0)
        felt shouldBe emptyList()
    }

    @Test
    fun `a finger dragged across picks each month it comes to, with a tick`() {
        // when
        touch({ Months() }) { listOf(month(1), month(4)) }

        // then
        picked.distinct() shouldBe listOf(1, 2, 3, 4)
        felt shouldBe List(3) { HapticFeedbackType.SegmentFrequentTick }
    }

    private fun month(index: Int) = part("simulator_pressure_bars").at((index + 0.5f) / 6)

    @Composable
    private fun Months() = NivyPreview(timeProvider = SimulatorSample.November9) {
        PressurePanel(
            months = SimulatorSample.PastTheCap.take(6),
            selected = 4,
            items = emptyList(),
            currency = "EUR",
            onSelect = { picked += it },
        )
    }
}
