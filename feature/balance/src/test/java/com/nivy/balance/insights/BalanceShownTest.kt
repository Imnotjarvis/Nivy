package com.nivy.balance.insights

import com.nivy.balance.BalanceSample
import com.nivy.balance.EmptyMonth
import com.nivy.balance.detail.MonthDetail
import com.nivy.balance.detail.Pace
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.domain.pure.data.LeftOut
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.LocalDate

/**
 * What each panel Balance lends an answer shows of a month, from the page's detail of it: the sample's
 * November, running on its 9th, and an October of 31 days, over, after a September of 30.
 */
class BalanceShownTest {
    @Test
    fun `the running month's balance is the page's, as planned and as likely`() {
        // when
        val shown = monthBalanceShown(November, "EUR", January1).shouldNotBeNull()

        // then
        shown.currency shouldBe "EUR"
        shown.firstDay shouldBe november(1)
        shown.today shouldBe november(9)
        shown.balances.size shouldBe 30
        shown.balances[8] shouldBe (8_109.55 plusOrMinus Cent)
        shown.balances.last() shouldBe (7_421.01 plusOrMinus Cent)
        // Today and the 21 days after it: heading for about 6,950 euros by the 30th, 6,710 in a busier month.
        val forecast = shown.forecast.shouldNotBeNull()
        forecast.size shouldBe 22
        forecast.first().likely shouldBe (8_109.55 plusOrMinus Cent)
        val likelyLowest = shown.likelyLowest.shouldNotBeNull()
        likelyLowest.day shouldBe november(30)
        likelyLowest.likely shouldBe (6_950.0 plusOrMinus ToTheTen)
        likelyLowest.low shouldBe (6_710.0 plusOrMinus ToTheTen)
        shown.lowest.shouldBeNull()
    }

    @Test
    fun `without a forecast, the lowest is what planned payments take the balance down to`() {
        // when
        val shown = monthBalanceShown(November.copy(outlook = null), "EUR", January1).shouldNotBeNull()

        // then: of the 8,109.55 euros, 35 go to the gym, 120.55 to the car's insurance and 40 to electricity, a
        // refund brings 60 back, and 550 go to the rent and 2.99 to the storage, the last on the 28th.
        shown.forecast.shouldBeNull()
        shown.likelyLowest.shouldBeNull()
        val lowest = shown.lowest.shouldNotBeNull()
        lowest.day shouldBe november(28)
        lowest.amount shouldBe (7_421.01 plusOrMinus Cent)
    }

    @Test
    fun `with nothing lower planned either, the lowest is the one there's been so far`() {
        // when
        val shown = monthBalanceShown(November.copy(outlook = null, lowest = null), "EUR", January1).shouldNotBeNull()

        // then: 22.30 of 6,812.40 went on the 1st, and the salary came in on the 2nd.
        val lowest = shown.lowest.shouldNotBeNull()
        lowest.day shouldBe november(1)
        lowest.amount shouldBe (6_790.10 plusOrMinus Cent)
    }

    @Test
    fun `the days before anything was written down, at zero, aren't the lowest`() {
        // given the first transaction on November 4th
        val balances = List(3) { 0.0 } + November.balances.drop(3)
        val detail = November.copy(outlook = null, lowest = null, balances = balances.toImmutableList())

        // when
        val shown = monthBalanceShown(detail, "EUR", trackedSince = november(4)).shouldNotBeNull()

        // then: today's, which every day before it, from the 4th, closed above.
        val lowest = shown.lowest.shouldNotBeNull()
        lowest.day shouldBe november(9)
        lowest.amount shouldBe (8_109.55 plusOrMinus Cent)
    }

    @Test
    fun `a finished month's lowest is of all of it, on the first day it closed there`() {
        // when
        val shown = monthBalanceShown(October, "EUR", January1).shouldNotBeNull()

        // then
        shown.firstDay shouldBe october(1)
        shown.today.shouldBeNull()
        shown.balances.size shouldBe 31
        shown.forecast.shouldBeNull()
        shown.likelyLowest.shouldBeNull()
        shown.lowest shouldBe LowestPoint(october(13), 2_700.0)
    }

    @Test
    fun `without a balance there's no month to show day by day`() {
        // given no account in the balance
        val detail = October.copy(balances = List(31) { 0.0 }.toImmutableList())

        // then
        monthBalanceShown(detail, "EUR", January1).shouldBeNull()
    }

    @Test
    fun `what was spent each day comes with its average, the days planned and what's left out`() {
        // given
        val detail = November.copy(leftOut = LeftOut(spending = 600.0, income = 50.0))

        // when
        val shown = dailyBarsShown(detail, "EUR").shouldNotBeNull()

        // then
        shown.currency shouldBe "EUR"
        shown.firstDay shouldBe november(1)
        shown.today shouldBe november(9)
        shown.spent.size shouldBe 30
        val soFar = listOf(22.30, 32.30, 0.0, 23.55, 130.30, 0.0, 90.0, 42.0, 12.40)
        soFar.forEachIndexed { index, amount -> shown.spent[index] shouldBe (amount plusOrMinus Cent) }
        shown.spent.drop(9) shouldBe List(21) { 0.0 }
        // 352.85 euros in 9 days.
        shown.average shouldBe (39.21 plusOrMinus Cent)
        // The 10th, the 14th, the 18th, the 25th and the 28th.
        shown.planned shouldBe listOf(9, 13, 17, 24, 27)
        shown.leftOut shouldBe 600.0
    }

    @Test
    fun `with nothing spent there's nothing to show of each day`() {
        dailyBarsShown(November.copy(habits = null), "EUR").shouldBeNull()
    }

    @Test
    fun `the running month's spending is set against the month before's by the same day`() {
        // when
        val shown = paceShown(November, "EUR").shouldNotBeNull()

        // then
        shown.firstDay shouldBe november(1)
        shown.current.size shouldBe 9
        shown.current.last() shouldBe (352.85 plusOrMinus Cent)
        shown.previous.size shouldBe 31
        shown.previous[8] shouldBe (210.98 plusOrMinus Cent)
        shown.comparedTo shouldBe october(9)
        // Today and the 21 days after it: about 1,570 euros by the 30th, likely between 1,400 and 1,810.
        val forecast = shown.forecast.shouldNotBeNull()
        forecast.size shouldBe 22
        forecast.last().low shouldBe (1_400.0 plusOrMinus ToTheTen)
        forecast.last().likely shouldBe (1_570.0 plusOrMinus ToTheTen)
        forecast.last().high shouldBe (1_810.0 plusOrMinus ToTheTen)
    }

    @Test
    fun `a finished month's spending is set against all of the month before's, however many days each has`() {
        // given 12 euros a day in October's 31 days, and 10 in September's 30, which the page compares to its end
        val september30 = LocalDate.of(2026, 9, 30)
        val pace = pace(aDay = 12.0, days = 31, before = 10.0, daysBefore = 30, comparedTo = september30)

        // when
        val shown = paceShown(October.copy(pace = pace), "EUR").shouldNotBeNull()

        // then: 372 euros, 72 more than by September 30th
        shown.current.last() shouldBe 372.0
        shown.previous.last() shouldBe 300.0
        shown.comparedTo shouldBe september30
        shown.forecast.shouldBeNull()

        // given November over, after October's 31 days
        val shorter = November.copy(
            today = null,
            outlook = null,
            pace = pace(aDay = 10.0, days = 30, before = 12.0, daysBefore = 31, comparedTo = october(31)),
        )

        // then
        paceShown(shorter, "EUR").shouldNotBeNull().comparedTo shouldBe october(31)
    }

    @Test
    fun `with no such day in the month before, a forecast is the finding, or without one all of that month`() {
        // given the 30th of a month of 31 days, after one of 29, with a forecast to its last day: the page
        // compares it to none
        val pace = pace(aDay = 12.0, days = 30, before = 10.0, daysBefore = 29, comparedTo = null)
        val withForecast = October.copy(today = october(30), pace = pace, outlook = November.outlook)

        // then
        paceShown(withForecast, "EUR").shouldNotBeNull().comparedTo.shouldBeNull()

        // given the 31st, its last day, with nothing left to forecast: to the end of the month before
        val september30 = LocalDate.of(2026, 9, 30)
        val lastDay = October.copy(
            today = october(31),
            pace = pace(aDay = 12.0, days = 31, before = 10.0, daysBefore = 30, comparedTo = september30),
        )

        // then
        paceShown(lastDay, "EUR").shouldNotBeNull().comparedTo shouldBe september30
    }

    @Test
    fun `without spending in both months there's no pace to show`() {
        // given nothing spent this month yet, nothing the month before, as before it was tracked, and no day so far
        val nothingYet = pace(aDay = 0.0, days = 1, before = 10.0, daysBefore = 30, comparedTo = october(1))
        val nothingBefore = pace(aDay = 12.0, days = 9, before = 0.0, daysBefore = 31, comparedTo = october(9))

        // then
        paceShown(November.copy(pace = nothingYet), "EUR").shouldBeNull()
        paceShown(November.copy(pace = nothingBefore), "EUR").shouldBeNull()
        paceShown(November.copy(pace = null), "EUR").shouldBeNull()
    }

    private companion object {
        const val Cent = 0.01

        // Half of ten euros: a forecast's figures are read to the ten.
        const val ToTheTen = 5.0

        val January1: LocalDate = LocalDate.of(2026, 1, 1)
        val November: MonthDetail = checkNotNull(BalanceSample.State.detail)

        // 100 euros spent a day from 4,000 on, none on the 14th, and a salary of 2,000 on the 15th.
        val October: MonthDetail = run {
            val days = (1..31).map(::october).toImmutableList()
            val balances = days.map { day ->
                when {
                    day < october(14) -> 4_000.0 - 100.0 * day.dayOfMonth
                    day == october(14) -> 2_700.0
                    else -> 4_700.0 - 100.0 * (day.dayOfMonth - 15)
                }
            }
            EmptyMonth.copy(days = days, points = days, balances = balances.toImmutableList(), actualPoints = 31)
        }

        fun november(day: Int): LocalDate = LocalDate.of(2026, 11, day)

        fun october(day: Int): LocalDate = LocalDate.of(2026, 10, day)

        // [aDay] spent on each of the [days] so far, and [before] on each of the month before's [daysBefore].
        fun pace(aDay: Double, days: Int, before: Double, daysBefore: Int, comparedTo: LocalDate?) = Pace(
            current = (1..days).map { it * aDay }.toImmutableList(),
            previous = (1..daysBefore).map { it * before }.toImmutableList(),
            previousMonth = Month.fromMonthValue(10),
            comparedTo = comparedTo,
        )
    }
}
