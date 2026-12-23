package com.nivy.piechart

import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Expenses and a budget's page with their amounts hidden: none can be read, and the shares stay. */
class PieChartHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `no amount can be read on the expenses page, by category or by account`() {
        Breakdown.entries.forEach { breakdown ->
            // when
            val left = amountsLeftOn {
                NivyPreview(timeProvider = PieChartSample.November9) {
                    UI(state = PieChartSample.State.copy(breakdown = breakdown))
                }
            }

            // then
            left shouldBe emptySet()
            said shouldContainAll listOf("Hidden", "**** EUR")
        }
    }

    @Test
    fun `nor on a budget's page, within its limit or over it`() {
        listOf(400.0, 300.0).forEach { limit ->
            // when
            val left = amountsLeftOn { BudgetPageUiTest(isDark = false, limit = limit) }

            // then
            left shouldBe emptySet()
        }
    }

    @Test
    fun `nor on a budget's page over six months`() {
        // when
        val left = amountsLeftOn { BudgetPageOverSixMonthsUiTest(isDark = false) }

        // then
        left shouldBe emptySet()
    }
}
