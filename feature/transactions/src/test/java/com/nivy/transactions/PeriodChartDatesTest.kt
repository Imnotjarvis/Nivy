package com.nivy.transactions

import com.nivy.ui.testing.LaidOutTest
import com.nivy.wallet.NivyPreview
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/** The dates under an account's chart in a month that starts on the 25th, on a phone 360 dp wide. */
class PeriodChartDatesTest : LaidOutTest() {
    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `near an end of the month, today's date gives way to that end's`() {
        for (today in listOf(nov(29), nov(30), dec(18), dec(20))) under(today) shouldBe listOf("Nov 25", "Dec 24")
        under(dec(9)) shouldBe listOf("Nov 25", "Dec 9", "Dec 24")
    }

    // The dates under the chart [today], none over another.
    private fun under(today: LocalDate): List<String> {
        val chart = accountChart(
            days = nov(25)..dec(24),
            today = today,
            flows = listOf(Flow(nov(25), income = 1_850.0), Flow(nov(26), expense = 659.6)),
        )!!
        draw(width = 360) {
            NivyPreview(timeProvider = PageSample.Today24) {
                PeriodChartPanel(
                    chart = chart,
                    period = PageSample.November,
                    currency = "EUR",
                    expanded = true,
                    onExpandedChange = {},
                )
            }
        }
        withClue(today) { overlapping().shouldBeEmpty() }
        return drawn().map { it.replace('\u00A0', ' ') }.filter { it.matches(Date) }
    }

    private companion object {
        val Date = Regex("(Nov|Dec) \\d+")

        fun nov(day: Int): LocalDate = LocalDate.of(2026, 11, day)
        fun dec(day: Int): LocalDate = LocalDate.of(2026, 12, day)
    }
}
