package com.nivy.wallet.data.model

import com.nivy.base.model.IntervalType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/** The month a page's month is compared with, and which days of both count. */
class MonthBeforeTest {

    @Test
    fun `a finished month is compared with all of the one before`() {
        // when
        val before = october.before(today = "2026-11-09")

        // then
        before?.month shouldBe september
        before?.sameDay shouldBe null
        before?.now?.days() shouldBe days("2026-10-01", "2026-10-31")
        before?.then?.days() shouldBe days("2026-09-01", "2026-09-30")
        before?.whole shouldBe before?.then
    }

    @Test
    fun `the running month is compared with the same days of the one before`() {
        // when
        val before = november.before(today = "2026-11-09")

        // then: up to the end of today, and of October 9
        before?.month shouldBe october
        before?.sameDay shouldBe day("2026-10-09")
        before?.now?.days() shouldBe days("2026-11-01", "2026-11-09")
        before?.now?.includes(Instant.parse("2026-11-09T23:59:59.500Z")) shouldBe true
        before?.then?.days() shouldBe days("2026-10-01", "2026-10-09")
        before?.whole?.days() shouldBe days("2026-10-01", "2026-10-31")
    }

    @Test
    fun `past the last day of a shorter month before, all of it counts`() {
        // when: the 31st, after a September of 30 days, and a March 30 after a February of 28
        val inOctober = october.before(today = "2026-10-31")
        val inMarch = YearMonth.of(2027, 3).before(today = "2027-03-30")

        // then
        inOctober?.sameDay shouldBe day("2026-09-30")
        inOctober?.then?.days() shouldBe days("2026-09-01", "2026-09-30")
        inMarch?.sameDay shouldBe day("2027-02-28")
        inMarch?.then?.days() shouldBe days("2027-02-01", "2027-02-28")
    }

    @Test
    fun `on the last day after a longer month, the same day counts, not all of it`() {
        // when
        val before = november.before(today = "2026-11-30")

        // then
        before?.sameDay shouldBe day("2026-10-30")
        before?.then?.days() shouldBe days("2026-10-01", "2026-10-30")
    }

    @Test
    fun `months that start on another day count the days from it`() {
        // when: October, from the 25th to November 24, on November 9, its 16th day
        val running = october.before(today = "2026-11-09", startDay = 25)
        val finished = october.before(today = "2026-12-01", startDay = 25)

        // then
        running?.month shouldBe september
        running?.now?.days() shouldBe days("2026-10-25", "2026-11-09")
        running?.then?.days() shouldBe days("2026-09-25", "2026-10-10")
        running?.sameDay shouldBe day("2026-10-10")
        finished?.sameDay shouldBe null
        finished?.now?.days() shouldBe days("2026-10-25", "2026-11-24")
        finished?.then?.days() shouldBe days("2026-09-25", "2026-10-24")
    }

    @Test
    fun `from a day some months don't have, a month is compared with the days that are the one before's`() {
        // when: May, from its 31st to June 29, once finished and on its 30th day, and a January that ends in February
        val finished = YearMonth.of(2027, 5).before(today = "2027-07-01", startDay = 31)
        val running = YearMonth.of(2027, 5).before(today = "2027-06-29", startDay = 31)
        val january = YearMonth.of(2027, 1).before(today = "2027-02-27", startDay = 31)

        // then
        finished?.then?.days() shouldBe days("2027-04-30", "2027-05-30")
        running?.then?.days() shouldBe days("2027-04-30", "2027-05-29")
        running?.whole shouldBe finished?.whole
        january?.sameDay shouldBe day("2027-01-27")
        january?.then?.days() shouldBe days("2026-12-31", "2027-01-27")
    }

    @Test
    fun `January is compared with the December of the year before`() {
        // when
        val before = YearMonth.of(2027, 1).before(today = "2027-01-04")

        // then
        before?.month shouldBe YearMonth.of(2026, 12)
        before?.sameDay shouldBe day("2026-12-04")
    }

    @Test
    fun `a month to come, and a period that isn't a month, are compared with nothing`() {
        // given
        val range = FromToTimeRange(from = Instant.parse("2026-11-01T00:00:00Z"), to = null)
        val lastTwoMonths = LastNTimeRange(periodN = 2, periodType = IntervalType.MONTH)

        // then
        YearMonth.of(2026, 12).before(today = "2026-11-09") shouldBe null
        // November, from the 25th, hasn't started yet
        november.before(today = "2026-11-09", startDay = 25) shouldBe null
        TimePeriod(fromToRange = range).before(today = "2026-11-09") shouldBe null
        TimePeriod(lastNRange = lastTwoMonths).before(today = "2026-11-09") shouldBe null
    }

    private val september = YearMonth.of(2026, 9)
    private val october = YearMonth.of(2026, 10)
    private val november = YearMonth.of(2026, 11)

    private fun YearMonth.before(today: String, startDay: Int = 1) = period().before(today, startDay)

    private fun TimePeriod.before(today: String, startDay: Int = 1) =
        monthBefore(this, startDay, TestTimeConverter(), FixedTimeProvider(day(today).atTime(12, 0)))

    private fun FromToTimeRange.days() = days(TestTimeConverter()).let { it.first() to it.last() }

    private fun days(first: String, last: String) = day(first) to day(last)

    private fun day(text: String) = LocalDate.parse(text)
}
