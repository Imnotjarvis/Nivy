package com.nivy.budgets.buckets

import androidx.compose.runtime.Composable
import app.cash.paparazzi.Paparazzi
import com.nivy.ui.testing.runComposeTest
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.YearMonth
import java.util.Locale

/** What the running month's lines say of the spending money carried over, in the app's words. */
class CarryOverLinesTest {
    @get:Rule
    val paparazzi = Paparazzi()

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    // The months are kept on one line, "in" with them: on a narrow phone the line breaks before them.
    @Test
    fun `the months are named short, one alone on its own, with their years when they're two`() {
        words { monthsSpan(YearMonth.of(2026, 6), YearMonth.of(2026, 10)) } shouldBe "Jun\u00A0-\u00A0Oct"
        words { monthsSpan(YearMonth.of(2026, 10), YearMonth.of(2026, 10)) } shouldBe "Oct"
        words { monthsSpan(YearMonth.of(2025, 11), YearMonth.of(2026, 10)) } shouldBe
            "Nov\u00A02025\u00A0-\u00A0Oct\u00A02026"
    }

    @Test
    fun `what wasn't spent is added, and with it what there is to spend in all`() {
        val lines = CarryLines(carried = 430.0, inAll = 1_070.8, first = June, last = October)

        words { carriedText(lines, "EUR") } shouldBe "+430.00 EUR not spent in\u00A0Jun\u00A0-\u00A0Oct"
        words { inAllText(lines, "EUR") } shouldBe "1,070.80 EUR to spend in all"
    }

    @Test
    fun `below zero, the lines say how far it went over`() {
        val lines = CarryLines(carried = -600.0, inAll = -79.2, first = October, last = October)

        words { carriedText(lines, "EUR") } shouldBe "600.00 EUR over in\u00A0Oct"
        words { inAllText(lines, "EUR") } shouldBe "79.20 EUR over in all"
    }

    // What [text] says, read in the app's resources.
    private fun words(text: @Composable () -> String): String {
        var said = ""
        runComposeTest(present = text, context = paparazzi.context) { said = this }
        return said
    }

    private companion object {
        val June: YearMonth = YearMonth.of(2026, 6)
        val October: YearMonth = YearMonth.of(2026, 10)
    }
}
