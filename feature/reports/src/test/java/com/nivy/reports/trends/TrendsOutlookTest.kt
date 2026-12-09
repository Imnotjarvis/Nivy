package com.nivy.reports.trends

import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.domain.pure.forecast.ForecastRuns
import com.nivy.wallet.domain.pure.forecast.amountLine
import com.nivy.wallet.domain.pure.forecast.band
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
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

    @Test
    fun `each month's spread holds the runs its band is made of`() {
        // given the sample's outlook
        val outlook = TrendsSample.Detail.outlook.shouldNotBeNull()

        // then a spread a month, its ends lowest first, its curves on the shared line and on its own
        outlook.spread.size shouldBe ForecastMonths
        val shared = outlook.spread.first().together.line
        outlook.spread.forEachIndexed { index, month ->
            month.ends.size shouldBe ForecastRuns
            month.ends.toList() shouldBe month.ends.sorted()
            band(month.ends) shouldBe outlook.months[index]
            month.together.line shouldBe shared
            month.alone.line shouldBe amountLine(listOf(month.ends))
        }
    }

    @Test
    fun `runs that all end alike leave no spread`() {
        // given months that never changed
        val outlook = netWorthOutlook(10_000.0, List(6) { 0.0 }, YearMonth.of(2026, 11), Random(1)).shouldNotBeNull()

        outlook.spread.shouldBeEmpty()
    }

    @Test
    fun `the sample's outlook stays as it was, to the last digit`() {
        // given the sample's months, its seed and its draws in their order
        val outlook = TrendsSample.Detail.outlook.shouldNotBeNull()

        // then: the bands and the milestone it gave before the spread was added
        outlook.months shouldBe listOf(
            Band(low = 14470.355576406495, likely = 14703.171819444313, high = 15206.628776832185),
            Band(low = 14635.543217615128, likely = 15167.641077142714, high = 15724.04803059882),
            Band(low = 15015.68954740729, likely = 15629.663661290548, high = 16277.055829425983),
        )
        outlook.milestone shouldBe LikelyMilestone(
            amount = 15_000.0,
            likely = YearMonth.of(2027, 1),
            early = YearMonth.of(2026, 12),
            late = YearMonth.of(2027, 2),
        )
    }
}
