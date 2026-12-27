package com.nivy.piechart

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant

/** When Expenses and Income say that a month had nothing. */
class PieChartEmptyMonthTest : PageTapTest() {
    private var state by mutableStateOf(PieChartSample.NothingSpent.copy(contentPeriod = null))

    @Test
    fun `a month with nothing says so once it's loaded, never while it loads`() {
        // when
        val loading = readsOnce { state = PieChartSample.NothingSpent }

        // then
        loading shouldNotContain "No expenses"
        words shouldContain "No expenses"
        words shouldContain "Nothing spent in November"
    }

    @Test
    fun `a month without income says that nothing was received`() {
        // when
        readsOnce { state = PieChartSample.NothingSpent.copy(transactionType = TransactionType.INCOME) }

        // then
        words shouldContain "No income"
        words shouldContain "Nothing received in November"
    }

    @Test
    fun `another period with nothing goes by its name, or by none when it only has dates`() {
        // when
        readsOnce { state = nothingIn(TimePeriod(lastNRange = LastNTimeRange(3, IntervalType.MONTH))) }

        // then
        words shouldContain "Nothing spent in the last 3 months"

        // when
        readsOnce { state = nothingIn(TimePeriod.allTime(PieChartSample.November9)) }

        // then
        words shouldContain "Nothing spent in all time"

        // when: up to November 20th
        val lastDay = Instant.parse("2026-11-20T23:59:59.999999999Z")
        readsOnce { state = nothingIn(TimePeriod(fromToRange = FromToTimeRange(from = null, to = lastDay))) }

        // then
        words shouldContain "Nothing spent in this period"
    }

    @Test
    fun `a month whose expenses were all left out of the statistics says only that`() {
        // when
        readsOnce { state = PieChartSample.NothingSpent.copy(leftOut = 800.0) }

        // then
        words shouldNotContain "No expenses"
        words.count { "800.00 EUR" in it } shouldBe 1
    }

    @Test
    fun `a month with expenses that comes after shows them`() {
        // given
        state = PieChartSample.NothingSpent

        // when
        val before = readsOnce { state = PieChartSample.State }

        // then
        before shouldContain "No expenses"
        words shouldNotContain "No expenses"
        words shouldContain "Groceries"
    }

    private fun nothingIn(period: TimePeriod) =
        PieChartSample.NothingSpent.copy(period = period, contentPeriod = period)

    // What the page reads until [change], which is made once it's at rest.
    private fun readsOnce(change: () -> Unit): List<String> {
        val before = mutableListOf<String>()
        tapThrough({
            before += read.flatten()
            change()
        }) {
            NivyPreview(timeProvider = PieChartSample.November9) { UI(state = state) }
        }
        return before
    }
}
