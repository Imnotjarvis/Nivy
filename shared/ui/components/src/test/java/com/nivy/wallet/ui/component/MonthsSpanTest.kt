package com.nivy.wallet.ui.component

import app.cash.paparazzi.Paparazzi
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.testing.wordsOn
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.Locale

/** How a line names the months it counts, from the first to the last. */
class MonthsSpanTest {
    @get:Rule
    val paparazzi = Paparazzi()

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    // Kept on one line: on a narrow phone the line breaks before the months, not between them.
    @Test
    fun `the months are named short, one alone on its own, with their years when they're two`() {
        span(YearMonth.of(2026, 6), YearMonth.of(2026, 10)) shouldBe "Jun\u00A0-\u00A0Oct"
        span(YearMonth.of(2026, 10), YearMonth.of(2026, 10)) shouldBe "Oct"
        span(YearMonth.of(2025, 11), YearMonth.of(2026, 10)) shouldBe "Nov\u00A02025\u00A0-\u00A0Oct\u00A02026"
    }

    private fun span(first: YearMonth, last: YearMonth): String =
        wordsOn(November15, paparazzi.context) { monthsSpan(first, last) }

    private companion object {
        val November15 = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))
    }
}
