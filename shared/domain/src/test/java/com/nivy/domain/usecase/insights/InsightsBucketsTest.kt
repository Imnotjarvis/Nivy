package com.nivy.domain.usecase.insights

import com.nivy.base.model.DateDisplayFormat
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDate

class InsightsBucketsTest {
    private val today = LocalDate.of(2026, 12, 17)

    @Test
    fun `up to 92 days go a total a day, up to three years a total a month, and longer a total a year`() {
        InsightsGrouping.of(1) shouldBe InsightsGrouping.Day
        InsightsGrouping.of(92) shouldBe InsightsGrouping.Day
        InsightsGrouping.of(93) shouldBe InsightsGrouping.Month
        InsightsGrouping.of(1_096) shouldBe InsightsGrouping.Month
        InsightsGrouping.of(1_097) shouldBe InsightsGrouping.Year
    }

    @Test
    fun `a period counts both its first and last days, and none when it ends before it starts`() {
        InsightsPeriod(LocalDate.of(2026, 9, 17), today).days shouldBe 92
        InsightsPeriod(today, today).days shouldBe 1
        InsightsPeriod(today, today.minusDays(1)).days shouldBe 0
    }

    @Test
    fun `the last 12 months by month, the first partly in the period and the running one not finished`() {
        // when
        val buckets = buckets(LocalDate.of(2025, 12, 17), today, InsightsGrouping.Month)

        // then
        buckets.map { it.key } shouldBe listOf("2025-12") + (1..12).map { "2026-%02d".format(it) }
        buckets.first().name shouldBe "December 2025"
        buckets.first().finished shouldBe true
        buckets.first().whole shouldBe false
        buckets[1].name shouldBe "January"
        buckets[1].counted shouldBe true
        buckets.last().name shouldBe "December"
        buckets.last().finished shouldBe false
        buckets.count { it.counted } shouldBe 11
    }

    @Test
    fun `months that start on the 25th are Balance's months, named by their first and last days`() {
        // when
        val buckets = buckets(LocalDate.of(2026, 10, 25), today, InsightsGrouping.Month, startDayOfMonth = 25)

        // then
        buckets.map { it.key to it.name } shouldBe listOf(
            "2026-10" to "Oct 25 - Nov 24",
            "2026-11" to "Nov 25 - Dec 24",
        )
        buckets.map { it.counted } shouldBe listOf(true, false)
        bucketKey(LocalDate.of(2026, 11, 24), InsightsGrouping.Month, startDayOfMonth = 25) shouldBe "2026-10"
        bucketKey(LocalDate.of(2026, 11, 25), InsightsGrouping.Month, startDayOfMonth = 25) shouldBe "2026-11"
    }

    @Test
    fun `days are named in the person's date format, with the year when it isn't this one`() {
        // when
        val buckets = buckets(
            LocalDate.of(2025, 12, 31),
            LocalDate.of(2026, 1, 1),
            InsightsGrouping.Day,
            dateFormat = DateDisplayFormat.DAY_MONTH_YEAR,
        )

        // then
        buckets.map { it.key to it.name } shouldBe listOf("2025-12-31" to "31 Dec 2025", "2026-01-01" to "1 Jan")
        buckets.all { it.counted } shouldBe true
    }

    @Test
    fun `today is a bucket of its own, not finished yet`() {
        // when
        val buckets = buckets(today.minusDays(1), today, InsightsGrouping.Day)

        // then
        buckets.map { it.name to it.finished } shouldBe listOf("Dec 16" to true, "Dec 17" to false)
    }

    @Test
    fun `years are calendar years, those a period starts or ends within only partly in it`() {
        // when
        val buckets = buckets(LocalDate.of(2022, 6, 1), today, InsightsGrouping.Year)

        // then
        buckets.map { it.key } shouldBe listOf("2022", "2023", "2024", "2025", "2026")
        buckets.map { it.counted } shouldBe listOf(false, true, true, true, false)
        buckets.first().first shouldBe LocalDate.of(2022, 6, 1)
        bucketKey(LocalDate.of(2024, 2, 29), InsightsGrouping.Year, startDayOfMonth = 1) shouldBe "2024"
    }

    @Test
    fun `a period that ends before it starts has no buckets`() {
        buckets(today, today.minusDays(1), InsightsGrouping.Day) shouldBe emptyList()
    }

    @Test
    fun `names as a list read as English writes them`() {
        inWords(listOf("Groceries")) shouldBe "Groceries"
        inWords(listOf("Groceries", "Eating out")) shouldBe "Groceries and Eating out"
        inWords(listOf("Rent", "Groceries", "Eating out")) shouldBe "Rent, Groceries and Eating out"
    }

    private fun buckets(
        first: LocalDate,
        last: LocalDate,
        grouping: InsightsGrouping,
        startDayOfMonth: Int = 1,
        dateFormat: DateDisplayFormat = DateDisplayFormat.Default,
    ) = insightsBuckets(first, last, grouping, startDayOfMonth, today, dateFormat)
}
