package com.nivy.simulator

import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.nivy.simulator.item.ItemDraft
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountPrivacy
import org.junit.After
import org.junit.Test

/**
 * What if while amounts are hidden, in light: scrolled to the savings, without the lowest point's amount,
 * and how much an expense can cost, without the prices under its line, each chart as tall as while they
 * show; and the sheet that changes the car's loan, its price typed anew: the price shows, and the rest
 * stays hidden, with what would tell it.
 */
class SimulatorHiddenPaparazziTest : PaparazziScreenshotTest() {
    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
    }

    @Test
    fun `snapshot the savings and how much an expense can cost with their amounts hidden`() =
        hidden(SimulatorSample.state(floor = 3_000.0), scrolled = Savings)

    @Test
    fun `snapshot the loan's sheet, its price typed anew, with the other amounts hidden`() {
        val dearer = ItemDraft.of(SimulatorSample.Items.first()).copy(price = 16_500.0)
        hidden(SimulatorSample.state(sheet = SimulatorSample.sheet(dearer)))
    }

    private fun hidden(state: SimulatorState, scrolled: Int = 0) {
        AmountPrivacy.hidden = true
        snapshot(PaparazziTheme.Light) {
            NivyPreview(timeProvider = SimulatorSample.November9) {
                val offset = with(LocalDensity.current) { scrolled.dp.roundToPx() }
                SimulatorUi(state = state, onEvent = {}, scrollState = rememberScrollState(offset))
            }
        }
    }

    private companion object {
        // How far down, in dp, the page is scrolled: to the savings.
        const val Savings = 1_740
    }
}
