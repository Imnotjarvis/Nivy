package com.nivy.reports.trends

import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.nulls.shouldNotBeNull
import org.junit.Test
import java.time.YearMonth
import kotlin.random.Random

class TrendsOutlookTest {
    @Test
    fun `a one-off month, as a car sold, doesn't steer the outlook`() {
        // given 11 months that saved about 300, and last month's sale of a car, 8,000 more
        val changes = listOf(300.0, 320.0, 280.0, 310.0, 290.0, 305.0, 295.0, 315.0, 285.0, 300.0, 310.0, 8_300.0)

        // when
        val outlook = netWorthOutlook(10_000.0, changes, YearMonth.of(2026, 11), Random(1)).shouldNotBeNull()

        // then: 3 months on, about 900 more, not a sale's worth; 15,000 more than a year away
        outlook.months.last().high shouldBeLessThan 12_000.0
        outlook.milestone.shouldNotBeNull().likely shouldBeGreaterThan YearMonth.of(2027, 11)
    }
}
