package com.nivy.piechart

import androidx.compose.runtime.Composable
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.component.Breakdown
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Expenses and Income with their amounts hidden: none can be read, and the shares stay. */
class PieChartHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `no amount can be read on the page, by category or by account`() {
        listOf(PieChartSample.State, PieChartSample.Income).forEach { state ->
            Breakdown.entries.forEach { breakdown ->
                // when
                val left = amountsLeftOn { Page(state.copy(breakdown = breakdown)) }

                // then
                left shouldBe emptySet()
                said shouldContainAll listOf("Hidden", "**** EUR")
            }
        }
    }

    @Test
    fun `how a month compares with the one before keeps its words, and hides by how much`() {
        // when
        val left = amountsLeftOn { Page(PieChartSample.State) }

        // then
        left shouldBe emptySet()
        words shouldContainAll listOf(
            "Groceries took the most, 41.6%",
            "****\u00A0EUR more than by Oct\u00A09",
        )
    }

    @Composable
    private fun Page(state: PieChartStatisticState) {
        NivyPreview(timeProvider = PieChartSample.November9) { UI(state = state) }
    }
}
