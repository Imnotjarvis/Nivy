package com.nivy.reports.trends

import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.domain.pure.forecast.ForecastRuns
import com.nivy.wallet.domain.pure.forecast.InAndCharged
import com.nivy.wallet.domain.pure.forecast.KnownAhead
import com.nivy.wallet.domain.pure.forecast.KnownStep
import com.nivy.wallet.domain.pure.forecast.amountLine
import com.nivy.wallet.domain.pure.forecast.band
import com.nivy.wallet.domain.pure.forecast.bandsByStep
import com.nivy.wallet.domain.pure.forecast.below
import com.nivy.wallet.domain.pure.forecast.capped
import com.nivy.wallet.domain.pure.forecast.simulateMonths
import com.nivy.wallet.ui.component.likelihood
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.doubles.plusOrMinus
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
        val outlook = netWorthOutlook(10_000.0, changes, List(12) { 0.0 }, YearMonth.of(2026, 11), Random(1))
            .shouldNotBeNull()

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
    fun `a month's lows are its runs' lowest month ends so far, never fewer under a line than its ends`() {
        // given the sample's outlook
        val outlook = TrendsSample.Detail.outlook.shouldNotBeNull()

        // then the first month's lows are its ends, and no month has fewer lows than ends under a line
        outlook.spread.first().lows.toList() shouldBe outlook.spread.first().ends.toList()
        outlook.spread.forEach { month ->
            month.lows.size shouldBe ForecastRuns
            month.lows.toList() shouldBe month.lows.sorted()
            listOf(13_500.0, 14_000.0, 14_500.0, 15_000.0, 15_500.0).forEach { amount ->
                (below(month.lows, amount) >= below(month.ends, amount)) shouldBe true
            }
        }
    }

    @Test
    fun `the sample's runs under its default target, at each month's end and by then, are pinned`() {
        // given the sample's outlook and its target, the nearest month's middle rounded
        val outlook = TrendsSample.Detail.outlook.shouldNotBeNull()
        val target = defaultTarget(outlook.months.first().likely)

        // then, as the month face on says them
        outlook.spread.map { likelihood(below(it.ends, target), ForecastRuns) } shouldBe listOf("12%", "3%", "1%")
        outlook.spread.map { likelihood(below(it.lows, target), ForecastRuns) } shouldBe listOf("12%", "13%", "13%")
    }

    @Test
    fun `runs that all end alike leave no spread`() {
        // given months that never changed
        val outlook = netWorthOutlook(10_000.0, List(6) { 0.0 }, List(6) { 0.0 }, YearMonth.of(2026, 11), Random(1))
            .shouldNotBeNull()

        outlook.spread.shouldBeEmpty()
    }

    @Test
    fun `the sample's outlook is pinned, so a change can't move it unnoticed`() {
        // given the sample's months, its seed and its draws in their order
        val outlook = TrendsSample.Detail.outlook.shouldNotBeNull()

        // then: the bands and the milestone, the rest of November first
        outlook.months shouldBe listOf(
            Band(low = 13901.357997868878, likely = 14230.57844116792, high = 14701.47783774592),
            Band(low = 14222.716250987129, likely = 14701.824689603005, high = 15256.06069109257),
            Band(low = 14581.102890096605, likely = 15164.723424433912, high = 15869.782800958305),
        )
        outlook.milestone shouldBe LikelyMilestone(
            amount = 15_000.0,
            likely = YearMonth.of(2027, 2),
            early = YearMonth.of(2027, 1),
            late = YearMonth.of(2027, 4),
        )
    }

    @Test
    fun `with rests of nothing, the bands are as wide as months simulated from now`() {
        // given months that moved apart, and nothing still to move this month
        val changes = listOf(420.0, -150.0, 610.0, 280.0, 900.0, 35.0, 510.0, -320.0, 700.0, 240.0, 380.0, 460.0)

        // when
        val outlook = netWorthOutlook(10_000.0, changes, List(12) { 0.0 }, YearMonth.of(2026, 11), Random(2))
            .shouldNotBeNull()
        val months = bandsByStep(simulateMonths(10_000.0, capped(changes), ForecastMonths, Random(2)))

        // then
        outlook.months.zip(months).forEach { (closes, plain) ->
            val width = plain.high - plain.low
            (closes.high - closes.low) shouldBe (width plusOrMinus width * 0.05)
        }
    }

    @Test
    fun `a round amount reached by this month's end is told in this month`() {
        // given 14,000 now, and 1,500 more still to come in each past month, as a payday
        val rests = List(6) { 1_500.0 }
        val outlook = netWorthOutlook(14_000.0, List(6) { 100.0 }, rests, YearMonth.of(2026, 11), Random(3))
            .shouldNotBeNull()

        // then: 15,500 by November's end
        outlook.milestone shouldBe LikelyMilestone(
            amount = 15_000.0,
            likely = YearMonth.of(2026, 11),
            early = YearMonth.of(2026, 11),
            late = YearMonth.of(2026, 11),
        )
        outlook.months.first().likely shouldBe 15_600.0
    }

    @Test
    fun `what's known ahead moves the months and the milestone's runs, past the months shown too`() {
        // given 14,000 now and 100 more a month; and card charges known ahead, 300 in January and 500 in April
        val nothing = List(6) { InAndCharged(income = 0.0, card = 0.0) }
        val known = KnownAhead(
            steps = mapOf(
                2 to KnownStep(cash = -300.0, income = 0.0, card = 300.0),
                5 to KnownStep(cash = -500.0, income = 0.0, card = 500.0),
            ),
            rests = nothing,
            months = nothing,
        )

        // when
        val outlook = netWorthOutlook(
            start = 14_000.0,
            changes = List(6) { 100.0 },
            rests = List(6) { 0.0 },
            now = YearMonth.of(2026, 11),
            random = Random(5),
            known = known,
        ).shouldNotBeNull()

        // then: 300 lower from January, and 15,000 reached in May 2028 rather than September 2027
        (outlook.months.map { it.likely } to outlook.milestone?.likely) shouldBe
            (listOf(14_100.0, 13_900.0, 14_000.0) to YearMonth.of(2028, 5))
    }

    @Test
    fun `a rest far from the others, as a car sold late in the month, is capped`() {
        // given months that each gained 100, about 300 of it after this point but last month 8,300
        val rests = listOf(300.0, 320.0, 280.0, 310.0, 290.0, 305.0, 295.0, 315.0, 285.0, 300.0, 310.0, 8_300.0)

        // when
        val outlook = netWorthOutlook(10_000.0, List(12) { 100.0 }, rests, YearMonth.of(2026, 11), Random(4))
            .shouldNotBeNull()

        // then: December ends about 400 higher, not a sale's worth
        outlook.months.first().high shouldBeLessThan 10_600.0
    }
}
