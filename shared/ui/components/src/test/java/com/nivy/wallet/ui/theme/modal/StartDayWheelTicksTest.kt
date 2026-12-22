package com.nivy.wallet.ui.theme.modal

import androidx.compose.runtime.Composable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The phone's ticks as the start day of the month's wheel turns, opened on the 25th. */
class StartDayWheelTicksTest : FingerTest() {
    private val days = mutableListOf<Int>()

    @Test
    fun `each day that comes to the middle ticks, and the one it opens on doesn't`() {
        // when: up by three of the five days in sight
        touch({ Dialog() }) { listOf(part(Wheel).at(across = 0.5f, down = 0.8f), part(Wheel).at(0.5f, down = 0.2f)) }

        // then
        days.distinct() shouldBe listOf(25, 26, 27, 28)
        felt shouldBe List(3) { HapticFeedbackType.SegmentFrequentTick }
    }

    @Test
    fun `a wheel that's only opened and touched is silent`() {
        // when
        touch({ Dialog() }) { listOf(part(Wheel).center) }

        // then
        days.distinct() shouldBe listOf(25)
        felt shouldBe emptyList()
    }

    @Composable
    private fun Dialog() = NivyPreview {
        ChooseStartDateOfMonthModal(
            visible = true,
            selectedStartDateOfMonth = 25,
            line = { day -> "$day".also { days += day } },
            dismiss = {},
        ) {}
    }

    private companion object {
        const val Wheel = "start_day_wheel"
    }
}
