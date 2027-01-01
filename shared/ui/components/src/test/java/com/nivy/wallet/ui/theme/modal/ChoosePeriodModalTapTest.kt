package com.nivy.wallet.ui.theme.modal

import androidx.compose.runtime.CompositionLocalProvider
import com.nivy.base.model.IntervalType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.TestDateTimePicker
import com.nivy.ui.testing.phoneAt2x
import com.nivy.ui.time.LocalDateTimePicker
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

/** The periods the sheet behind the month bar sends with Done, opened on December 2026. */
class ChoosePeriodModalTapTest : PageTapTest() {
    private val sent = mutableListOf<TimePeriod>()

    @Test
    fun `a month of another year is two taps away, and Done sends it`() {
        // when
        onTheSheet(tapNamed("A year earlier"), tap("March"), tap(Done))

        // then
        sent shouldBe listOf(TimePeriod(month = Month.fromMonthValue(3), year = 2025))
    }

    @Test
    fun `the last months are as many as typed, one until then`() {
        // when
        onTheSheet(tap("Months"), tap(Done))
        onTheSheet(tap("Months"), type("6", field = 0), tap(Done))

        // then
        sent shouldBe listOf(
            TimePeriod(lastNRange = LastNTimeRange(periodN = 1, periodType = IntervalType.MONTH)),
            TimePeriod(lastNRange = LastNTimeRange(periodN = 6, periodType = IntervalType.MONTH)),
        )
    }

    @Test
    fun `a number of months that's been emptied doesn't count, and Done waits for another`() {
        // when
        onTheSheet(tap("Months"), type("6", field = 0), type("", field = 0), tap(Done))
        onTheSheet(tap("Months"), type("6", field = 0), type("", field = 0), type("3", field = 0), tap(Done))

        // then
        sent shouldBe listOf(TimePeriod(lastNRange = LastNTimeRange(periodN = 3, periodType = IntervalType.MONTH)))
    }

    // It's a choice among the others, not a switch: only another one takes its place.
    @Test
    fun `All time stays chosen on a second tap, until another period is`() {
        // when
        onTheSheet(tap(AllTime), tap(AllTime), tap(Done))
        onTheSheet(tap(AllTime), tap("March"), tap(Done))

        // then
        sent shouldBe listOf(
            TimePeriod(fromToRange = FromToTimeRange(from = null, to = Instant.parse("2026-12-29T12:00:00Z"))),
            TimePeriod(month = Month.fromMonthValue(3), year = 2026),
        )
    }

    // The app keeps it as a range up to this time tomorrow, which is no date anyone picked.
    @Test
    fun `All time leaves the dates of a range empty`() {
        // when
        onTheSheet(tap(AllTime))

        // then
        words.count { it == AddDate } shouldBe 2
    }

    // Picked first, before the range's start, it's there until that is.
    @Test
    fun `a range's end keeps its date, up to today or later`() {
        // given
        val today = LocalDateTime.of(2026, 12, 28, 0, 0)

        listOf(today, today.plusDays(3)).forEach { day ->
            // when
            val dayEnd = day.plusDays(1).minusNanos(1).toInstant(ZoneOffset.UTC)
            onTheSheet(period = TimePeriod(fromToRange = FromToTimeRange(from = null, to = dayEnd)))

            // then
            words shouldContain "Dec ${day.dayOfMonth}"
            words.count { it == AddDate } shouldBe 1
        }
    }

    @Test
    fun `a range can be a single day, whichever end is picked first`() {
        // when
        onTheSheet(tap("From"), tap("To"), tap(Done))
        onTheSheet(tap("To"), tap("From"), tap(Done))

        // then
        val christmas = FromToTimeRange(
            from = Christmas.atStartOfDay().toInstant(ZoneOffset.UTC),
            to = Christmas.plusDays(1).atStartOfDay().minusNanos(1).toInstant(ZoneOffset.UTC),
        )
        sent shouldBe List(2) { TimePeriod(fromToRange = christmas) }
    }

    // On a phone as tall as the whole sheet.
    private fun onTheSheet(
        vararg steps: () -> Unit,
        period: TimePeriod = TimePeriod(month = Month.fromMonthValue(12), year = 2026),
    ) {
        val opened = ChoosePeriodModalData(period = period)
        tapThrough(*steps, phone = phoneAt2x(height = 2_400)) {
            NivyPreview(timeProvider = December28) {
                CompositionLocalProvider(LocalDateTimePicker provides TestDateTimePicker { Christmas }) {
                    ChoosePeriodModal(modal = opened, dismiss = {}) { sent += it }
                }
            }
        }
    }

    private companion object {
        const val Done = "Done"
        const val AllTime = "All time"
        const val AddDate = "Add date"

        val Christmas: LocalDate = LocalDate.of(2026, 12, 25)

        /** December 28, 2026, noon, in UTC. */
        val December28 = FixedTimeProvider(LocalDateTime.of(2026, 12, 28, 12, 0))
    }
}
