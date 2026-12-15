package com.nivy.wallet.data.model

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import app.cash.paparazzi.Paparazzi
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.time.TimeFormatter
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime

/** How the month chip and the period switchers name a month, on December 14, 2026. */
class MonthNameTest {
    @get:Rule
    val paparazzi = Paparazzi()

    @Test
    fun `another year's month is written short, then its year`() {
        // given
        val january = TimePeriod(month = Month.fromMonthValue(1), year = 2023)
        val september = TimePeriod(month = Month.fromMonthValue(9), year = 2027)

        // when
        val names = said { listOf(january.name(), september.name(shortMonth = true)) }

        // then
        names shouldBe listOf("Jan 2023", "Sep 2027")
    }

    @Test
    fun `this year's month is written by its name, short where room is short`() {
        // given
        val september = TimePeriod(month = Month.fromMonthValue(9), year = 2026)
        val thisYear = TimePeriod(month = Month.fromMonthValue(9))

        // when
        val names = said {
            listOf(september.name(), september.name(shortMonth = true), thisYear.name(shortMonth = true))
        }

        // then
        names shouldBe listOf("September", "Sep", "Sep")
    }

    @Composable
    @ReadOnlyComposable
    private fun TimePeriod.name(shortMonth: Boolean = false): String = toDisplayShort(
        startDateOfMonth = 1,
        timeConverter = TestTimeConverter(),
        timeProvider = December14,
        timeFormatter = mockk<TimeFormatter>(),
        shortMonth = shortMonth,
    )

    private fun said(names: @Composable () -> List<String>): List<String> {
        var said: List<String> = emptyList()
        runComposeTest(present = names, context = paparazzi.context) { said = this }
        return said
    }

    private companion object {
        /** December 14, 2026, noon. */
        val December14 = FixedTimeProvider(LocalDateTime.of(2026, 12, 14, 12, 0))
    }
}
