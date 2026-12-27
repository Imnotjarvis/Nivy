package com.nivy.reports.trends

import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.signedAmount
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import org.junit.Test

/** What's read under Trends' net worth on November 9, 2026, over each range. */
class NetWorthSummaryTest : PageTapTest() {
    @Test
    fun `over a year, both changes are from November 2025's end, at whose prices the second is`() {
        // when
        summary(TrendsSample.Detail)

        // then: from 8,600 to 14,238.84, which is 13,470.89 with prices up 5.7%
        said() shouldContainAll listOf(
            "Over the year",
            "+5,638.84 EUR",
            "+66%",
            "Adjusted for inflation",
            "+4,870.89 EUR",
            "+57%",
        )
        // The month stays whole with its year where the line wraps.
        words shouldContain "Adjusted with prices as in November\u00A02025"
    }

    @Test
    fun `over 3 months, there's the change from the end of the one before them alone`() {
        // given
        val detail = TrendsSample.State.over(TrendsRange.ThreeMonths).detail!!
        val august = TrendsSample.Detail.months[8]

        // when
        summary(detail)

        // then
        said() shouldContain "Over 3 months"
        said() shouldContain "${signedAmount(detail.months.last().netWorth - august.netWorth, "EUR")} EUR"
        said().filter { "djusted" in it }.shouldBeEmpty()
    }

    private fun summary(detail: TrendsDetail) = tapThrough {
        NivyPreview(timeProvider = TrendsSample.November9) { NetWorthSummary(detail, currency = "EUR") }
    }

    private fun said() = words.map { it.replace('\u00A0', ' ') }
}
