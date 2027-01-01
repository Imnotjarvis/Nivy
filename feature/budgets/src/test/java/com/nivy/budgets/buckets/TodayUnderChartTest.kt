package com.nivy.budgets.buckets

import com.nivy.budgets.SampleSplit
import com.nivy.budgets.SampleToday
import com.nivy.ui.testing.LaidOutTest
import com.nivy.wallet.NivyPreview
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableList
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/** What's under the Budget tab's chart as the month goes on, on a phone 360 dp wide. */
class TodayUnderChartTest : LaidOutTest() {
    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `near an end of the month, its date gives way to Today`() {
        // given: a month from the 1st
        val month = LocalDate.of(2026, 11, 1)

        // then
        for (day in listOf(4, 5, 1)) under(month, day) shouldBe listOf("Today", "Nov 30")
        under(month, day = 15) shouldBe listOf("Nov 1", "Today", "Nov 30")
        for (day in listOf(24, 26, 30)) under(month, day) shouldBe listOf("Nov 1", "Today")
    }

    @Test
    fun `so it does in a month that starts on the 25th`() {
        // given
        val month = LocalDate.of(2026, 11, 25)

        // then
        for (day in listOf(4, 6, 1)) under(month, day) shouldBe listOf("Today", "Dec 24")
        under(month, day = 15) shouldBe listOf("Nov 25", "Today", "Dec 24")
        for (day in listOf(24, 26, 30)) under(month, day) shouldBe listOf("Nov 25", "Today")
    }

    @Test
    fun `in large text, Today stays too`() {
        for (day in listOf(1, 4, 7, 15, 23, 26, 30)) {
            under(LocalDate.of(2026, 11, 1), day, textSize = 1.3f) shouldContain "Today"
        }
    }

    // The labels under the chart on the [day]-th day of the month that starts on [firstDay], none over another.
    private fun under(firstDay: LocalDate, day: Int, textSize: Float = 1f): List<String> {
        val split = SampleSplit.copy(firstDay = firstDay, spentByDay = List(day) { 5.0 }.toImmutableList())
        draw(width = 360, textSize) {
            NivyPreview(timeProvider = SampleToday) { SpendingMoneyLeftPanel(split, "EUR", carry = null) }
        }
        withClue("day $day") { overlapping().shouldBeEmpty() }
        return drawn().map { it.replace('\u00A0', ' ') }.filter { it == "Today" || it.matches(Date) }
    }

    private companion object {
        val Date = Regex("(Nov|Dec) \\d+")
    }
}
