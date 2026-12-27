package com.nivy.piechart

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import com.nivy.base.model.AmountGroup
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.Breakdown
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * Expenses and Income with their amounts hidden: none can be read, and the shares stay. Each hides by what
 * it's of, whatever else is hidden.
 */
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

    @Test
    fun `Expenses hides with the spending alone, and Income with the income, over all time too`() {
        val allTime = TimePeriod.allTime(PieChartSample.November9)
        AmountGroup.entries.flatMap { listOf(setOf(it), AmountGroup.All - it) }.forEach { hiding ->
            listOf(PieChartSample.State.period, allTime).forEach { period ->
                // when
                val spent = amountsLeftOn(hiding = hiding) {
                    Page(PieChartSample.State.copy(period = period, leftOut = 50.0))
                }
                val received = amountsLeftOn(hiding = hiding) {
                    Page(PieChartSample.Income.copy(period = period, leftOut = 50.0))
                }

                // then
                spent shouldBe if (AmountGroup.SPENDING in hiding) emptySet() else Spent
                received shouldBe if (AmountGroup.INCOME in hiding) emptySet() else Received
            }
        }
    }

    @Test
    fun `the shares of what's hidden stay, as they're of it alone`() {
        // when
        val left = amountsLeftOn(hiding = setOf(AmountGroup.SPENDING), shares = true) { Page(PieChartSample.State) }

        // then
        left shouldBe setOf("41.6%", "30.4%", "18.4%", "9.6%", "Groceries took the most, 41.6%")
    }

    @Test
    fun `the total in the header hides as the page's does`() {
        mapOf(AmountGroup.INCOME to true, AmountGroup.SPENDING to false).forEach { (hiding, shows) ->
            // when
            val left = amountsLeftOn(hiding = setOf(hiding), phone = phoneAt2x(height = 1_000)) {
                Page(PieChartSample.State, LazyListState(firstVisibleItemIndex = 3))
            }

            // then
            ("1,250.00 EUR" in left) shouldBe shows
        }
    }

    @Composable
    private fun Page(state: PieChartStatisticState, scrolled: LazyListState = rememberLazyListState()) {
        NivyPreview(timeProvider = PieChartSample.November9) { UI(state = state, lazyState = scrolled) }
    }

    private companion object {
        // All that Expenses says, and all that Income does.
        val Spent = setOf(
            "1,250.00 EUR",
            "50.00 EUR left out",
            "520.00 EUR",
            "380.00 EUR",
            "230.00 EUR",
            "120.00 EUR",
            "86.00 EUR more than by Oct 9",
        )
        val Received = setOf(
            "3,045.00 EUR",
            "50.00 EUR left out",
            "2,400.00 EUR",
            "600.00 EUR",
            "45.00 EUR",
            "150.00 EUR less than by Oct 9",
        )
    }
}
