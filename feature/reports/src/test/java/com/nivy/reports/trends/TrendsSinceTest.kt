package com.nivy.reports.trends

import androidx.compose.runtime.Composable
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.reports.insights.LentNetWorth
import com.nivy.reports.insights.netWorthShown
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.period
import com.nivy.wallet.domain.pure.spending.Flow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * The time a change is said over, on December 9th, 2026: over the range, or since the first full month
 * where the range starts before the app was in use all month. The rent was 500 up to October and 650
 * after, a purchase 40 and then 60, and the net worth 10,000 at September's end, then 11,000, 11,500 and
 * 12,100 now.
 */
class TrendsSinceTest : PageTapTest() {
    @Test
    fun `with the app in use for years, a change over the year is one in a year`() {
        page(year(inUse = LocalDate.of(2024, 3, 1)))

        words.filter { "in a year" in it }.shouldNotBeEmpty()
        words.filter { "since October" in it }.shouldBeEmpty()
    }

    @Test
    fun `with the app in use since mid September, a change is since October, the first full month`() {
        page(year(inUse = MidSeptember))

        words shouldContainAll listOf("Fixed costs grew 30% since October 2026", "+50% since October 2026")
        words.filter { "in a year" in it }.shouldBeEmpty()
    }

    @Test
    fun `fixed costs that barely moved did so since the first full month too`() {
        page(year(inUse = MidSeptember, laterRent = 500.0))

        words shouldContain "Fixed costs barely moved since October 2026"
    }

    @Test
    fun `since the first month there is, a change is since the first full one`() {
        page(trendsOver(TrendsRange.All, count = 4, inUse = MidSeptember))

        words shouldContain "Fixed costs grew 30% since October 2026"
        words.filter { "since September" in it }.shouldBeEmpty()
    }

    @Test
    fun `the net worth lent to an answer changed since the first full month, from what it was at its end`() {
        // given too few months to forecast from
        lent(year(inUse = MidSeptember))

        // then: 1,100 on the 11,000 of October's end, not 12,100 on nothing in January
        said() shouldContain "+1,100.00 EUR since October 2026, +10%"
    }

    @Test
    fun `with no full month yet, it changed since the end of the first month the app was in use`() {
        lent(year(inUse = LocalDate.of(2026, 11, 20)))

        said() shouldContain "+600.00 EUR since November 2026, +5%"
    }

    private fun said() = words.map { it.replace('\u00A0', ' ') }

    private fun page(detail: TrendsDetail) = show {
        TrendsUi(
            state = TrendsState(
                baseCurrency = "EUR",
                range = detail.range,
                detail = detail,
                selectedIndex = detail.months.lastIndex,
                simulations = null,
            ),
            onEvent = {},
        )
    }

    private fun lent(detail: TrendsDetail) = show { LentNetWorth(netWorthShown(detail, "EUR").shouldNotBeNull()) }

    private fun show(content: @Composable () -> Unit) = tapThrough(phone = WholePage) {
        NivyPreview(timeProvider = FixedTimeProvider(Today.atTime(12, 0))) { content() }
    }

    private fun year(inUse: LocalDate, laterRent: Double = 650.0) =
        trendsOver(TrendsRange.Year, count = 12, inUse = inUse, laterRent = laterRent)

    // The last [count] months' trends with the app [inUse] from that day on: nothing before it.
    private fun trendsOver(
        range: TrendsRange,
        count: Int,
        inUse: LocalDate,
        laterRent: Double = 650.0,
    ): TrendsDetail {
        val months = (count - 1L downTo 0L).map { span(December.minusMonths(it)) }
        return trends(
            range = range,
            months = months,
            changeMonths = (6L downTo 1L).map { span(December.minusMonths(it)) },
            flows = months.flatMap { it.days }
                .filter { !it.isBefore(inUse) && !it.isAfter(Today) }
                .flatMap { spentOn(it, laterRent) },
            netWorth = months.map { if (it.days.last() < inUse) 0.0 else NetWorth[it.period.yearMonth()] ?: 9_000.0 },
            balances = emptyList(),
            today = Today,
            trackedSince = inUse,
            smallEdge = 15.0,
        )
    }

    // The rent on the 2nd, and a purchase on every third day.
    private fun spentOn(day: LocalDate, laterRent: Double): List<Flow> = buildList {
        val later = !day.isBefore(LocalDate.of(2026, 11, 1))
        if (day.dayOfMonth == 2) add(spend(day.atTime(9, 0), if (later) laterRent else 500.0, recurring = true))
        if (day.dayOfMonth % 3 == 0) add(spend(day.atTime(18, 0), if (later) 60.0 else 40.0))
    }

    private fun spend(made: LocalDateTime, amount: Double, recurring: Boolean = false) = Flow(
        amount = amount,
        income = false,
        day = made.toLocalDate(),
        made = made,
        title = null,
        category = null,
        account = null,
        recurring = recurring,
        purchase = true,
    )

    private fun span(month: YearMonth) = MonthSpan(
        period = month.period(),
        days = (1..month.lengthOfMonth()).map(month::atDay),
        complete = month < December,
    )

    private companion object {
        val Today: LocalDate = LocalDate.of(2026, 12, 9)
        val MidSeptember: LocalDate = LocalDate.of(2026, 9, 15)
        val December: YearMonth = YearMonth.of(2026, 12)

        // At the end of September to November, and now.
        val NetWorth = listOf(10_000.0, 11_000.0, 11_500.0, 12_100.0)
            .mapIndexed { index, worth -> YearMonth.of(2026, 9 + index) to worth }
            .toMap()
    }
}
