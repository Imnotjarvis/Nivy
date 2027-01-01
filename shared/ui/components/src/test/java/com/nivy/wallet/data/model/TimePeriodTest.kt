package com.nivy.wallet.data.model

import com.nivy.base.model.IntervalType
import com.nivy.base.resource.TestResourceProvider
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.StandardTimeConverter
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.ui.time.DateFormatState
import com.nivy.ui.time.impl.NivyTimeFormatter
import com.nivy.wallet.utils.AmountKind
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class TimePeriodTest {
    private val converter = TestTimeConverter()

    private fun timeProvider(today: LocalDate) = mockk<TimeProvider> {
        every { localDateNow() } returns today
        every { utcNow() } returns today.atTime(12, 0).toInstant(ZoneOffset.UTC)
        every { getZoneId() } returns ZoneOffset.UTC
    }

    @Test
    fun `with months starting on the 31st, the last day of April is in the current period`() {
        val today = LocalDate.of(2026, 4, 30)
        val time = timeProvider(today)

        val range = TimePeriod.currentMonth(startDayOfMonth = 31, timeProvider = time)
            .toRange(startDateOfMonth = 31, timeConverter = converter, timeProvider = time)

        range.includes(today.atTime(12, 0).toInstant(ZoneOffset.UTC)) shouldBe true
    }

    @Test
    fun `with months from the 25th, one ends at the last instant before the next, as with months from the 1st`() {
        val time = timeProvider(LocalDate.of(2026, 11, 9))

        val (october, november) = listOf(10, 11).map { month(it, 2026).toRange(25, converter, time) }

        october.to shouldBe november.from?.minusNanos(1)
    }

    @Test
    fun `what was paid in the hour that comes twice as the clocks go back is in the month it ends`() {
        // given: in Cairo, October 31, 2024 had 11 PM twice, at 20:00 and at 21:00 UTC
        val time = FixedTimeProvider(LocalDateTime.of(2024, 11, 15, 12, 0), ZoneId.of("Africa/Cairo"))

        // when
        val october = month(10, 2024).toRange(1, StandardTimeConverter(time), time)

        // then
        october.includes(Instant.parse("2024-10-31T21:30:00Z")) shouldBe true
        october.includes(Instant.parse("2024-10-31T22:00:00Z")) shouldBe false
    }

    @Test
    fun `a range includes its first and last moments`() {
        val from = LocalDate.of(2026, 10, 1).atStartOfDay().toInstant(ZoneOffset.UTC)
        val to = LocalDate.of(2026, 11, 1).atStartOfDay().toInstant(ZoneOffset.UTC).minusNanos(1)
        val range = FromToTimeRange(from = from, to = to)

        range.includes(from) shouldBe true
        range.includes(to) shouldBe true
    }

    @Test
    fun `upcoming starts at the start of today, so what is due earlier today shows`() {
        val today = LocalDate.of(2026, 10, 15)
        val range = FromToTimeRange(
            from = LocalDate.of(2026, 10, 1).atStartOfDay().toInstant(ZoneOffset.UTC),
            to = LocalDate.of(2026, 11, 1).atStartOfDay().toInstant(ZoneOffset.UTC),
        )

        range.upcomingFrom(timeProvider(today)) shouldBe today.atStartOfDay().toInstant(ZoneOffset.UTC)
    }

    @Test
    fun `all time is known whenever it was picked, and ends a day from now`() {
        // given: picked on the 10th
        val allTime = TimePeriod.allTime(timeProvider(LocalDate.of(2026, 10, 10)))

        // when: read on the 15th
        val range = allTime.toRange(startDateOfMonth = 1, converter, timeProvider(LocalDate.of(2026, 10, 15)))

        // then
        allTime.isAllTime shouldBe true
        val noonOnThe16th = LocalDate.of(2026, 10, 16).atTime(12, 0).toInstant(ZoneOffset.UTC)
        range shouldBe FromToTimeRange(from = null, to = noonOnThe16th)
    }

    @Test
    fun `a range with only its last day picked isn't all time, wherever the phone is by then, and keeps that day`() {
        // given: up to October 20th's last moment, in UTC and four hours east of it
        val time = timeProvider(LocalDate.of(2026, 10, 15))
        val ends = listOf(ZoneOffset.UTC, ZoneOffset.ofHours(4)).map {
            LocalDate.of(2026, 10, 21).atStartOfDay().toInstant(it).minusNanos(1)
        }

        ends.map { FromToTimeRange(from = null, to = it) }.forEach { range ->
            val period = TimePeriod(fromToRange = range)

            // then
            period.isAllTime shouldBe false
            period.toRange(startDateOfMonth = 1, converter, time) shouldBe range
        }
    }

    @Test
    fun `a month, the last N and a range with a first day aren't all time`() {
        listOf(
            month(10, 2026),
            TimePeriod(lastNRange = LastNTimeRange(periodN = 3, periodType = IntervalType.MONTH)),
            TimePeriod(fromToRange = range("2026-06-01", "2026-11-30").copy(to = null)),
            TimePeriod(),
        ).forEach { it.isAllTime shouldBe false }
    }

    @Test
    fun `a total since the first transaction tells a balance too, whatever it's of, and any other doesn't`() {
        // given: all time, and up to a day with no first one
        val sinceTheFirst = listOf(
            TimePeriod.allTime(timeProvider(LocalDate.of(2026, 10, 10))),
            TimePeriod(fromToRange = range("2026-06-01", "2026-11-30").copy(from = null)),
        )
        val others = listOf(
            month(10, 2026),
            TimePeriod(lastNRange = LastNTimeRange(periodN = 3, periodType = IntervalType.MONTH)),
            TimePeriod(fromToRange = range("2026-06-01", "2026-11-30")),
            TimePeriod(fromToRange = range("2026-06-01", "2026-11-30").copy(to = null)),
        )

        // then
        listOf(AmountKind.Income, AmountKind.Spending, AmountKind.Flow).forEach { kind ->
            sinceTheFirst.forEach { it.totalKind(kind) shouldBe AmountKind.Mixed }
            others.forEach { it.totalKind(kind) shouldBe kind }
        }
    }

    @Test
    fun `a range whose first day has its year writes it at its last day too`() {
        // given: today is November 15, 2026
        val formatter = formatter(LocalDate.of(2026, 11, 15))

        // when
        val years = range("2017-01-01", "2026-12-31").toDisplay(formatter)
        val thisYear = range("2026-06-01", "2026-11-30").toDisplay(formatter)
        val intoNextYear = range("2026-12-25", "2027-01-24").toDisplay(formatter)

        // then: a day of this year leaves its year out, unless it ends a range that started in another
        years shouldBe "Jan 1, 2017 - Dec 31, 2026"
        thisYear shouldBe "Jun 1 - Nov 30"
        intoNextYear shouldBe "Dec 25 - Jan 24, 2027"
    }

    @Test
    fun `a range of a single day writes it once`() {
        // given
        val formatter = formatter(LocalDate.of(2026, 11, 15))

        // when
        val thisYear = range("2026-11-03", "2026-11-03").toDisplay(formatter)
        val lastYear = range("2025-11-03", "2025-11-03").toDisplay(formatter)

        // then
        thisYear shouldBe "Nov 3"
        lastYear shouldBe "Nov 3, 2025"
    }

    @Test
    fun `a range's chart runs to its last day, or today without one, and takes two days at least`() {
        // given
        val third = LocalDate.of(2026, 11, 3)
        val today = LocalDate.of(2026, 11, 15)
        val allTime = FromToTimeRange(from = null, to = null)

        // when
        val days = range("2026-11-03", "2026-11-04").chartDays(first = null, today, converter)
        val fromTheThird = range("2026-11-03", "2026-11-03").copy(to = null).chartDays(first = null, today, converter)
        val fromTheFirstMove = allTime.chartDays(first = third, today, converter)

        // then
        days shouldBe third..third.plusDays(1)
        fromTheThird shouldBe third..today
        fromTheFirstMove shouldBe third..today
        range("2026-11-03", "2026-11-03").chartDays(first = null, today, converter) shouldBe null
        allTime.chartDays(first = today, today, converter) shouldBe null
        allTime.chartDays(first = null, today, converter) shouldBe null
    }

    @Test
    fun `a month from another day than the 1st, written by its days, has its year at both ends in another year`() {
        // given: months start on the 25th, and today is November 15, 2026
        val today = LocalDate.of(2026, 11, 15)
        val time = timeProvider(today)
        val formatter = formatter(today)

        // when: as the month's bar writes them
        val october = month(10, 2026).toRange(25, converter, time).toDisplay(formatter)
        val lastDecember = month(12, 2025).toRange(25, converter, time).toDisplay(formatter)

        // then
        october shouldBe "Oct 25 - Nov 24"
        lastDecember shouldBe "Dec 25, 2025 - Jan 24, 2026"
    }

    private fun month(value: Int, year: Int) = TimePeriod(month = Month.fromMonthValue(value), year = year)

    private fun range(first: String, last: String) = FromToTimeRange(
        from = LocalDate.parse(first).atStartOfDay().toInstant(ZoneOffset.UTC),
        to = LocalDate.parse(last).atTime(23, 59, 59).toInstant(ZoneOffset.UTC),
    )

    // The app's date formatter, its default format, on [today].
    private fun formatter(today: LocalDate) = NivyTimeFormatter(
        resourceProvider = TestResourceProvider(),
        timeProvider = timeProvider(today),
        converter = converter,
        devicePreferences = mockk { every { is24HourFormat() } returns true },
        dateFormatState = DateFormatState(),
    )
}
