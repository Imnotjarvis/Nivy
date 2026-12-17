package com.nivy.piechart

import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.navigation.BudgetPage
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant
import java.util.UUID

/** What a 100.00 EUR budget allows on its page, over the period the page is opened on. */
class BudgetLimitTest {
    private val converter = TestTimeConverter()

    @Test
    fun `over six whole months a budget allows its amount six times`() {
        // given: June 1 to November 30
        val page = page(from = "2026-06-01T00:00:00Z", to = "2026-11-30T23:59:59Z")

        // when
        val limit = page.limit(converter, startDayOfMonth = 1)

        // then
        limit shouldBe (600.0 plusOrMinus Cent)
    }

    @Test
    fun `a month the period cuts in half allows half the amount`() {
        // given: from June 16, 15 of June's 30 days, then five whole months
        val page = page(from = "2026-06-16T00:00:00Z", to = "2026-11-30T23:59:59Z")

        // when
        val limit = page.limit(converter, startDayOfMonth = 1)

        // then
        limit shouldBe (550.0 plusOrMinus Cent)
    }

    @Test
    fun `over a single month a budget allows its amount`() {
        // given: November, and a month from October 25 to November 24 where months start on the 25th
        val november = page(from = "2026-11-01T00:00:00Z", to = "2026-11-30T23:59:59.999999999Z")
        val fromThe25th = page(from = "2026-10-25T00:00:00Z", to = "2026-11-24T23:59:59Z")

        // then
        november.limit(converter, startDayOfMonth = 1) shouldBe 100.0
        fromThe25th.limit(converter, startDayOfMonth = 25) shouldBe 100.0
    }

    private fun page(from: String, to: String) = BudgetPage(
        budget = Budget(
            id = BudgetId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Food"),
            amount = PositiveDouble.unsafe(100.0),
            categories = emptyList(),
            accounts = emptyList(),
            orderNum = 0.0,
        ),
        month = "",
        range = ClosedTimeRange(from = Instant.parse(from), to = Instant.parse(to)),
    )

    private companion object {
        const val Cent = 0.005
    }
}
