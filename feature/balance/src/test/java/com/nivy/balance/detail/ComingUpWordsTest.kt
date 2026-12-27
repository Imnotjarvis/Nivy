package com.nivy.balance.detail

import androidx.compose.foundation.layout.BoxWithConstraints
import com.nivy.balance.BalanceSample
import com.nivy.balance.BalanceState
import com.nivy.balance.UI
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.matchers.collections.shouldContain
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.LocalDate

/** What Coming up says of the payments past the five it lists, seen on November 9th. */
class ComingUpWordsTest : PageTapTest() {
    private val sample = checkNotNull(BalanceSample.State.detail)

    @Test
    fun `the running month's are this month's`() {
        reading(BalanceSample.State)
        words shouldContain "and 1 more this month"
    }

    @Test
    fun `a month ahead's are by its last day`() {
        // given December, with nothing of it gone by
        val december = TimePeriod(month = Month.fromMonthValue(12), year = 2026)
        val days = (1..31).map { LocalDate.of(2026, 12, it) }.toImmutableList()
        val ahead = sample.copy(
            days = days,
            points = days,
            today = null,
            balances = days.map { 7_000.0 }.toImmutableList(),
            actualPoints = 0,
            sinceStart = null,
            lowest = null,
            freeToSpend = null,
            pace = null,
            habits = null,
            outlook = null,
            unusual = null,
        )

        // when
        reading(BalanceSample.State.copy(period = december, contentPeriod = december, detail = ahead))

        // then
        words shouldContain "December"
        words shouldContain "and 1 more by Dec 31"
    }

    private fun reading(state: BalanceState) = tapThrough {
        NivyPreview(timeProvider = BalanceSample.November9) {
            BoxWithConstraints { UI(state = state) }
        }
    }
}
