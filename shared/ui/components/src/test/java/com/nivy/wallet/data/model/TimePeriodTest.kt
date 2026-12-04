package com.nivy.wallet.data.model

import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.Test
import java.time.LocalDate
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
    fun `a later month lies after, an earlier one before, across a year's end too`() {
        val november = month(11, 2026)

        month(12, 2026).directionFrom(november) shouldBe 1
        month(1, 2027).directionFrom(november) shouldBe 1
        month(10, 2026).directionFrom(november) shouldBe -1
        month(12, 2025).directionFrom(november) shouldBe -1
    }

    @Test
    fun `the same month, or a period that isn't a month, lies neither way`() {
        val november = month(11, 2026)
        val range = TimePeriod(fromToRange = FromToTimeRange(from = null, to = null))

        month(11, 2026).directionFrom(november) shouldBe 0
        range.directionFrom(november) shouldBe 0
        november.directionFrom(range) shouldBe 0
        TimePeriod(month = Month.fromMonthValue(12)).directionFrom(november) shouldBe 0
    }

    private fun month(value: Int, year: Int) = TimePeriod(month = Month.fromMonthValue(value), year = year)
}
