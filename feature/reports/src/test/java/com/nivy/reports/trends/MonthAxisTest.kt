package com.nivy.reports.trends

import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.period
import com.nivy.wallet.ui.component.MonthLabels
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldContainExactly
import org.junit.Test
import java.time.YearMonth

/** What's read under a chart of 16 months: each one's initial over a year, and over longer the Januaries. */
class MonthAxisTest : PageTapTest() {
    @Test
    fun `a year has initials, with the month before it and the three ahead too`() {
        // when: November 2025, December 2025 to November 2026, and up to February 2027
        axis(lead = 1)

        // then
        words shouldContainExactly "NDJFMAMJJASONDJF".map { it.toString() }
    }

    @Test
    fun `13 months and the three ahead name their Januaries`() {
        axis(lead = 0)

        words shouldContainAll listOf("Jan 2026", "Jan 2027")
    }

    private fun axis(lead: Int) = tapThrough {
        val periods = List(16) { YearMonth.of(2025, 11).plusMonths(it.toLong()).period() }
        NivyPreview { MonthLabels(monthAxis(periods, lead), periods.size, selected = 12) }
    }
}
