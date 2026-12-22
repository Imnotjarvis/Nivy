package com.nivy.simulator

import com.nivy.ui.testing.OpenedPageHeaderTest
import com.nivy.wallet.NivyPreview
import org.junit.Test

/** The simulator's arrow and title sit where every page's do. */
class SimulatorHeaderLayoutTest : OpenedPageHeaderTest() {
    @Test
    fun `the header is where every page has it`() = assertHeader {
        NivyPreview(timeProvider = SimulatorSample.November9) {
            SimulatorUi(state = SimulatorSample.state(), onEvent = {})
        }
    }
}
