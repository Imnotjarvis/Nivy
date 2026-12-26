package com.nivy.simulator.insights

import com.nivy.simulator.SimulatorSample
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.nulls.shouldNotBeNull
import org.junit.Test
import kotlin.random.Random

/** What the savings lent to an answer say of a year without the change it tries, as the simulator's do. */
class LentWithoutItTest : PageTapTest() {
    @Test
    fun `without a change of 10 a month, a year on there's 120 more, or less, whatever the day's draws`() {
        val today = SimulatorSample.November9.localDateNow().toEpochDay()
        (today..today + 2).forEach { day ->
            shown(change = 10.0, day)
            words shouldContain "120\u00A0EUR more"
            shown(change = -10.0, day)
            words shouldContain "120\u00A0EUR less"
        }
    }

    private fun shown(change: Double, day: Long) {
        val savings = whatIfSavingsShown(SimulatorSample.Ahead, change, "EUR", Random(day)).shouldNotBeNull()
        tapThrough { NivyPreview(timeProvider = SimulatorSample.November9) { LentWhatIfSavings(savings) } }
    }
}
