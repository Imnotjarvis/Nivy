package com.nivy.balance.detail

import androidx.compose.runtime.Composable
import com.nivy.balance.BalanceSample
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.domain.pure.spending.runway
import io.kotest.matchers.collections.shouldContain
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.LocalDate

/** What the Balance page's panels say of how long the money lasts, of a month over and of the first one tracked. */
class MonthWordsTest : PageTapTest() {
    private val sample = checkNotNull(BalanceSample.State.detail)

    @Test
    fun `a balance under a month's spending lasts less than a month, at the same spending`() {
        lasting(balance = 600.0)
        words shouldContain "Less than a month"
        words shouldContain "At 1,500.00 EUR a month"
        words shouldContain "Your average over the last 2 months"
    }

    @Test
    fun `a balance of a month's spending or more lasts the whole months it covers`() {
        lasting(balance = 1_500.0)
        words shouldContain "1 month"

        lasting(balance = 4_450.0)
        words shouldContain "2 months"
    }

    @Test
    fun `a month over is set against the last day of the one before, a shorter or a longer one`() {
        // given 12 euros a day in October's 31 days, and 10 in September's 30
        over(Month.fromMonthValue(10), days = 31, aDay = 12.0, daysBefore = 30, before = 10.0)
        words shouldContain "Spent 72.00\u00A0EUR more than by Sep 30"

        // and 10 euros a day in November's 30 days, after October's
        over(Month.fromMonthValue(11), days = 30, aDay = 10.0, daysBefore = 31, before = 12.0)
        words shouldContain "Spent 72.00\u00A0EUR less than by Oct 31"
    }

    @Test
    fun `the purchases a day are of the days since the first paid transaction, as the days without one are`() {
        // given 15 purchases, tracked for 5 days
        val habits = checkNotNull(sample.habits).copy(trackedDays = 5)

        // when
        reading { HabitTiles(habits, currency = "EUR", leftOut = LeftOut()) }

        // then
        words shouldContain "3.0 a day"
        words shouldContain "of 5 so far"
    }

    private fun lasting(balance: Double) = reading {
        RunwayPanel(checkNotNull(runway(balance, monthlySpending = listOf(1_400.0, 1_600.0))), currency = "EUR")
    }

    // A [month] of so many [days], over, with [aDay] spent on each, after one with [before] on each of its days.
    private fun over(month: Month, days: Int, aDay: Double, daysBefore: Int, before: Double) = reading {
        val first = LocalDate.of(2026, month.monthValue, 1)
        PacePanel(
            pace = Pace(
                current = (1..days).map { it * aDay }.toImmutableList(),
                previous = (1..daysBefore).map { it * before }.toImmutableList(),
                previousMonth = Month.fromMonthValue(month.monthValue - 1),
                comparedTo = first.minusDays(1),
            ),
            currency = "EUR",
            month = month,
            outlook = null,
            days = List(days) { first.plusDays(it.toLong()) },
        )
    }

    private fun reading(panel: @Composable () -> Unit) = tapThrough {
        NivyPreview(timeProvider = BalanceSample.November9) { panel() }
    }
}
