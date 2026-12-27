package com.nivy.wallet

import com.nivy.base.time.TimeProvider
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class PeriodStateTest {
    private var today = LocalDate.of(2026, 11, 15)
    private val periodState = PeriodState(mockk<TimeProvider> { every { localDateNow() } answers { today } })

    @Test
    fun `this month picked again follows the months as they change`() {
        periodState.select(October)
        periodState.select(TimePeriod(month = Month.fromMonthValue(11), year = 2026))

        today = LocalDate.of(2026, 12, 1)

        periodState.initSelected(startDayOfMonth = 1) shouldBe TimePeriod(month = Month.fromMonthValue(12), year = 2026)
    }

    @Test
    fun `another month picked stays as the months change`() {
        periodState.select(October)

        today = LocalDate.of(2026, 12, 1)

        periodState.initSelected(startDayOfMonth = 1) shouldBe October
    }

    @Test
    fun `a step goes on from the month a page shows, which isn't always the one selected`() {
        // given
        periodState.select(October)
        val december = TimePeriod(month = Month.fromMonthValue(12), year = 2026)

        // when
        val stepped = periodState.selectMonth(from = december, increment = 1L)

        // then
        stepped shouldBe TimePeriod(month = Month.fromMonthValue(1), year = 2027)
        periodState.selected shouldBe stepped
    }

    @Test
    fun `a period that isn't a month has none before or after it, and the selection stays`() {
        // given
        periodState.select(October)
        val days = FromToTimeRange(from = Instant.parse("2026-11-02T00:00:00Z"), to = null)

        // then
        periodState.selectMonth(from = TimePeriod(fromToRange = days), increment = 1L) shouldBe null
        periodState.selected shouldBe October
    }

    private companion object {
        val October = TimePeriod(month = Month.fromMonthValue(10), year = 2026)
    }
}
