package com.nivy.budgets.page

import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.Test

/** What a 100.00 EUR budget allows on its page, over the period the page shows. */
class OneBudgetLimitTest {
    @Test
    fun `over six whole months a budget allows its amount six times`() {
        // when: June 1 to November 30
        val limit = limit(from = "2026-06-01", to = "2026-11-30")

        // then
        limit shouldBe (600.0 plusOrMinus Cent)
    }

    @Test
    fun `a month the period cuts in half allows half the amount`() {
        // when: from June 16, 15 of June's 30 days, then five whole months
        val limit = limit(from = "2026-06-16", to = "2026-11-30")

        // then
        limit shouldBe (550.0 plusOrMinus Cent)
    }

    @Test
    fun `over a single month a budget allows its amount`() {
        // when: November, and a month from October 25 to November 24 where months start on the 25th
        val november = limit(from = "2026-11-01", to = "2026-11-30")
        val fromThe25th = limit(from = "2026-10-25", to = "2026-11-24", startDayOfMonth = 25)

        // then
        november shouldBe 100.0
        fromThe25th shouldBe 100.0
    }

    private fun limit(from: String, to: String, startDayOfMonth: Int = 1): Double =
        foodBudget(amount = 100.0).limitOver(
            range = ClosedTimeRange(from = startOf(from), to = endOf(to)),
            converter = TestTimeConverter(),
            startDayOfMonth = startDayOfMonth,
        )

    private companion object {
        const val Cent = 0.005
    }
}
