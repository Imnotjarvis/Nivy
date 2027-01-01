package com.nivy.wallet.data.model

import androidx.compose.runtime.Composable
import androidx.compose.runtime.withCompositionLocals
import app.cash.paparazzi.Paparazzi
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.testing.wordsOn
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.PeriodState
import io.kotest.matchers.shouldBe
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
        val names = said { listOf(january.toDisplay(), september.toDisplay(shortMonth = true)) }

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
            listOf(
                september.toDisplay(),
                september.toDisplay(shortMonth = true),
                thisYear.toDisplay(shortMonth = true),
            )
        }

        // then
        names shouldBe listOf("September", "Sep", "Sep")
    }

    private fun said(names: @Composable () -> List<String>): List<String> = wordsOn(December14, paparazzi.context) {
        withCompositionLocals(LocalPeriodState provides PeriodState(December14)) { names() }
    }

    private companion object {
        /** December 14, 2026, noon. */
        val December14 = FixedTimeProvider(LocalDateTime.of(2026, 12, 14, 12, 0))
    }
}
