package com.nivy.reports.trends

import androidx.compose.runtime.Composable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * A finger on the net worth's chart over a year: 16 slots, the end of the month before the year, its 12
 * months and the 3 ahead. It picks one of the 12 alone.
 */
class NetWorthPickTest : FingerTest() {
    private val picked = mutableListOf<Int>()

    @Test
    fun `a tap on the month before the year picks the year's first, one on a month picks it`() {
        // when
        tap(slot = 0)
        tap(slot = 1)
        tap(slot = 2)
        // and on the furthest month ahead
        tap(slot = 15)

        // then
        picked shouldBe listOf(0, 0, 1, 11)
        felt shouldBe emptyList()
    }

    @Test
    fun `a drag onto the month before the year stays on the first, and ticks no more`() {
        // when: from the year's second month
        touch({ Year() }) { listOf(slot(2), slot(0)) }

        // then
        picked.distinct() shouldBe listOf(1, 0)
        felt shouldBe listOf(HapticFeedbackType.SegmentFrequentTick)
    }

    private fun tap(slot: Int) = touch({ Year() }) { listOf(slot(slot)) }

    private fun slot(slot: Int) = part("trends_net_worth_chart").at((slot + 0.5f) / 16)

    @Composable
    private fun Year() = NivyPreview(timeProvider = TrendsSample.November9) {
        NetWorthPanel(TrendsSample.Detail, selected = 7, currency = "EUR", onSelect = { picked += it })
    }
}
