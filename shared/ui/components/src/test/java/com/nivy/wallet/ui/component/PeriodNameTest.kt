package com.nivy.wallet.ui.component

import androidx.compose.runtime.withCompositionLocals
import app.cash.paparazzi.Paparazzi
import com.nivy.base.model.IntervalType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.testing.wordsOn
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.util.Locale

/** How a page names a period away from the month bar, seen on November 15th, 2026. */
class PeriodNameTest {
    @get:Rule
    val paparazzi = Paparazzi()

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `a month has its year, this one's too`() {
        name(November) shouldBe "November 2026"
        name(TimePeriod(month = Month.fromMonthValue(3), year = 2025)) shouldBe "March 2025"
    }

    @Test
    fun `months that start on another day go by their first and last days`() {
        name(November, startDay = 10) shouldBe "Nov 10 - Dec 9"
    }

    @Test
    fun `any other period goes by its days`() {
        val range = FromToTimeRange(
            from = Instant.parse("2026-09-05T00:00:00Z"),
            to = Instant.parse("2026-11-20T23:59:59Z"),
        )
        name(TimePeriod(fromToRange = range)) shouldBe "Sep 5 - Nov 20"
    }

    @Test
    fun `all time goes by its name, and up to a day picked by that day`() {
        val lastDay = FromToTimeRange(from = null, to = Instant.parse("2026-11-20T23:59:59.999999999Z"))

        name(TimePeriod.allTime(November15)) shouldBe "All time"
        inSentence(TimePeriod.allTime(November15)) shouldBe "all time"
        name(TimePeriod(fromToRange = lastDay)) shouldBe "To Nov 20"
    }

    @Test
    fun `the last of some months goes by how many, and no period picked is custom`() {
        val lastMonths = TimePeriod(lastNRange = LastNTimeRange(periodN = 3, periodType = IntervalType.MONTH))

        name(lastMonths) shouldBe "Last 3 months"
        inSentence(lastMonths) shouldBe "the last 3 months"
        name(TimePeriod()) shouldBe "Custom"
        inSentence(TimePeriod()) shouldBe "Nov 1 - Nov 30"
    }

    private fun inSentence(period: TimePeriod): String = wordsOn(November15, paparazzi.context) {
        period.toDisplay(1, LocalTimeConverter.current, November15, LocalTimeFormatter.current, inSentence = true)
    }

    private fun name(period: TimePeriod, startDay: Int = 1): String = wordsOn(November15, paparazzi.context) {
        val state = PeriodState(November15).apply { setStartDayOfMonth(startDay) }
        withCompositionLocals(LocalPeriodState provides state) { periodName(period) }
    }

    private companion object {
        val November = TimePeriod(month = Month.fromMonthValue(11), year = 2026)
        val November15 = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))
    }
}
