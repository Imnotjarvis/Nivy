package com.nivy.simulator

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The chips of the expenses that can be explored, scrolled sideways, stay where they were over another range. */
class SimulatorChipsKeptTest : FingerTest() {
    // One more than fits beside the others.
    private val items = SimulatorSample.Items + SimulatorSample.Laptop
    private var state by mutableStateOf(SimulatorSample.state(items = items))

    // Down to the panel "How much it can cost", at 2 pixels a dp.
    private val scroll = ScrollState(2 * 2_100)

    @Test
    fun `the chips stay scrolled over another range`() = touches(
        { NivyPreview(timeProvider = SimulatorSample.November9) { SimulatorUi(state, {}, scroll) } },
    ) {
        // given
        val chip = part(Chip)
        touch(listOf(chip.center, chip.center - Offset(chip.width, 0f)))
        rest()
        val scrolled = part(Chip).left
        scrolled shouldBeLessThan chip.left

        // when
        state = SimulatorSample.state(items = items, range = SimulatorRange.TwoYears)
        rest()

        // then
        part("Over 2 years")
        part(Chip).left shouldBe scrolled
    }

    private companion object {
        const val Chip = "Car insurance"
    }
}
