package com.nivy.simulator

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import org.junit.Test

/** The dialog that names a simulation starts anew each time it opens. */
class SimulationNameTapTest : PageTapTest() {
    private val simulator = SimulatorSample.state()
    private var naming by mutableStateOf<Naming?>(null)

    @Test
    fun `the name of a new simulation starts empty, though one was typed and closed with ×`() {
        // given
        val new = { naming = Naming(simulation = null, autoFocusKeyboard = false) }

        // when
        on(new, type("Boat", field = 0), closeSheet(), new)

        // then
        lastOf("New simulation") shouldContain "Boat"
        words shouldContain "New simulation"
        words shouldNotContain "Boat"
    }

    @Test
    fun `renaming starts from the simulation's name, though another was typed and closed with ×`() {
        // given
        val rename = { naming = Naming(SimulatorSample.Car, autoFocusKeyboard = false) }

        // when
        on(rename, type("Boat", field = 0), closeSheet(), rename)

        // then
        lastOf("Rename the simulation") shouldContain "Boat"
        words shouldContain "First car"
    }

    private fun on(vararg steps: () -> Unit) = tapThrough(*steps) {
        NivyPreview {
            SimulationDialogs(simulator.copy(naming = naming)) { if (it == SimulatorEvent.Dismiss) naming = null }
        }
    }
}
