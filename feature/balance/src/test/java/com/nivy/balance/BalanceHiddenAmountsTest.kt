package com.nivy.balance

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.nivy.balance.detail.DayByDayPanel
import com.nivy.balance.detail.MonthDetail
import com.nivy.balance.detail.SpentEachDayPanel
import com.nivy.balance.detail.links
import com.nivy.balance.insights.LentDailyBars
import com.nivy.balance.insights.LentMonthBalance
import com.nivy.balance.insights.LentPace
import com.nivy.balance.insights.dailyBarsShown
import com.nivy.balance.insights.monthBalanceShown
import com.nivy.balance.insights.paceShown
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDate

/**
 * Net worth with its amounts hidden: none can be read on the page, over a month, a finished one or a
 * range, nor in the reading of a day held on the chart, nor in the panels it lends an answer. The sizes
 * that small purchases are counted by stay.
 */
class BalanceHiddenAmountsTest : HiddenAmountsTest() {
    private val november = checkNotNull(BalanceSample.State.detail)

    @Test
    fun `no amount can be read on net worth with its month`() {
        // when
        val left = amountsLeftOn(mayStay = FixedSizes) { Page(november) }

        // then: the signs, the codes and the sizes stay
        left shouldBe emptySet()
        said shouldContainAll listOf(
            "Hidden",
            "+**** EUR since Nov 1",
            "-****\u00A0EUR planned by Nov 30",
            "**** EUR a day",
            "Balance heading for ****\u00A0EUR by Nov 30",
            "<5",
            "5-15",
        )
    }

    @Test
    fun `nor on a finished month, nor on a range`() {
        // given
        val halfYear = BalanceSample.range(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 11, 30))

        listOf(BalanceSample.FinishedOctober, halfYear).forEach { detail ->
            // when
            val left = amountsLeftOn(mayStay = FixedSizes) { Page(detail) }

            // then
            left shouldBe emptySet()
        }
    }

    @Test
    fun `a day held on the chart keeps its day, and hides its balance`() {
        // when
        val left = amountsLeftOn { NivyPreview { DayByDayPanel(november, currency = "EUR", held = 17) } }

        // then
        left shouldBe emptySet()
        said shouldContain "Nov 18 · **** EUR planned"
    }

    @Test
    fun `a day picked among those spent keeps its day, and hides what it took`() {
        // given
        val links = november.links("November 2026")
        val third = LocalDate.of(2026, 11, 3)

        // when
        val left = amountsLeftOn {
            NivyPreview(timeProvider = BalanceSample.November9) {
                SpentEachDayPanel(november, "EUR", links, picked = third, onPick = {})
            }
        }

        // then
        left shouldBe emptySet()
        said shouldContain "**** EUR spent"
    }

    @Test
    fun `no amount can be read in the panels lent to an answer`() {
        // given
        val firstPaid = LocalDate.of(2026, 1, 1)
        val details = listOf(november, november.copy(outlook = null), BalanceSample.FinishedOctober)

        // when
        val left = amountsLeftOn {
            NivyPreview(timeProvider = BalanceSample.November9) {
                Column {
                    details.forEach { detail ->
                        monthBalanceShown(detail, "EUR", trackedSince = firstPaid)?.let { LentMonthBalance(it) }
                        dailyBarsShown(detail, "EUR")?.let { LentDailyBars(it) }
                        paceShown(detail, "EUR")?.let { LentPace(it) }
                    }
                }
            }
        }

        // then
        left shouldBe emptySet()
    }

    @Composable
    private fun Page(detail: MonthDetail) {
        NivyPreview(timeProvider = BalanceSample.November9) { UI(state = BalanceSample.State.copy(detail = detail)) }
    }

    private companion object {
        val FixedSizes = setOf("under 15 EUR")
    }
}
