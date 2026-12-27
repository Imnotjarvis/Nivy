package com.nivy.balance

import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.nivy.base.model.AmountGroup
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountPrivacy
import org.junit.After
import org.junit.Test

/**
 * Net worth while amounts are hidden, in light, scrolled to its month day by day: the chart's lines where
 * they are while amounts show, without today's balance, the end's or the likely end's by their points.
 */
class BalanceHiddenPaparazziTest : PaparazziScreenshotTest() {
    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
    }

    @Test
    fun `snapshot the month day by day with its amounts hidden`() = snapshotHiding(AmountGroup.All)

    @Test
    fun `snapshot the month day by day with only the balances hidden`() =
        snapshotHiding(setOf(AmountGroup.BALANCES))

    private fun snapshotHiding(groups: Set<AmountGroup>) {
        AmountPrivacy.groups = groups
        AmountPrivacy.hidden = true
        snapshot(PaparazziTheme.Light) {
            NivyPreview(timeProvider = BalanceSample.November9) {
                val scrolled = with(LocalDensity.current) { DayByDay.roundToPx() }
                UI(state = BalanceSample.State, scrollState = rememberScrollState(scrolled))
            }
        }
    }

    private companion object {
        // How far down the page is scrolled: to the panel's title.
        val DayByDay = 700.dp
    }
}
