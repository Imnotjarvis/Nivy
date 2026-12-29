package com.nivy.transactions.investment

import com.nivy.base.model.IntervalType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.StandardTimeConverter
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.transactions.investment.HistorySample.Utc
import com.nivy.transactions.investment.HistorySample.at
import com.nivy.transactions.investment.HistorySample.clock
import com.nivy.transactions.investment.HistorySample.history
import com.nivy.transactions.investment.HistorySample.move
import com.nivy.transactions.investment.HistorySample.period
import com.nivy.transactions.investment.HistorySample.update
import com.nivy.transactions.investment.ValueFinding.Gained
import com.nivy.transactions.investment.ValueFinding.TooFew
import com.nivy.transactions.investment.ValueFinding.Yearly
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.data.NivyCurrency
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant

/** The ranges an investment's graph has, their times, and what's said of each: on November 24, 2026, at noon. */
class RangeShownTest {

    @Test
    fun `the last three months and the last year are there once it was valued before them`() {
        fun offered(first: String) = valuedOn(first, "2026-11-20").offeredRanges(Utc)

        offered("2026-09-01") shouldBe listOf(ValueRange.All)
        offered("2026-08-24T00:00:00Z") shouldBe listOf(ValueRange.All)
        offered("2026-08-23") shouldBe listOf(ValueRange.ThreeMonths, ValueRange.All)
        offered("2025-11-24") shouldBe listOf(ValueRange.ThreeMonths, ValueRange.All)
        offered("2025-11-23") shouldBe listOf(ValueRange.ThreeMonths, ValueRange.Year, ValueRange.All)
        offered("2026-11-24T12:00:00Z") shouldBe listOf(ValueRange.All)
    }

    @Test
    fun `a range that's no longer there gives way to all of it`() {
        // given: the updates before September deleted
        val history = valuedOn("2026-09-01", "2026-11-20")

        // then
        shown(history, ValueRange.Year).range shouldBe ValueRange.All
        shown(history, ValueRange.Year).dates shouldBe FromToTimeRange(at("2026-09-01"), history.now)
        shown(history, own(null, null)).range shouldBe ValueRange.All
    }

    @Test
    fun `they start with a day, in the phone's time zone`() {
        // given: in Auckland it's already the 25th, and summer time, which it wasn't in August
        val auckland = clock("2026-11-25T01:00", "Pacific/Auckland")
        val history = history(emptyList(), listOf(update("2024-01-01", 1.0), update("2026-11-20", 1.0)), auckland)

        // then
        fun starts(range: ValueRange) = shown(history, range, auckland).graph?.from
        starts(ValueRange.ThreeMonths) shouldBe at("2026-08-24T12:00:00Z")
        starts(ValueRange.Year) shouldBe at("2025-11-24T11:00:00Z")
        starts(ValueRange.All) shouldBe at("2024-01-01")
    }

    @Test
    fun `a period of one's own is drawn from the first update to now at most`() {
        val history = valuedOn("2026-02-10", "2026-06-10", "2026-11-20")
        fun drawn(range: ValueRange) = shown(history, range).graph?.let { it.from to it.to }

        drawn(own("2026-03-01", "2026-06-30")) shouldBe (at("2026-03-01T00:00:00Z") to endOf("2026-06-30"))
        // from before the first update, or from no day; past now, or to no day
        drawn(own("2025-01-01", "2026-06-30")) shouldBe (at("2026-02-10") to endOf("2026-06-30"))
        drawn(own(null, "2026-06-30")) shouldBe (at("2026-02-10") to endOf("2026-06-30"))
        drawn(own("2026-03-01", "2027-01-31")) shouldBe (at("2026-03-01T00:00:00Z") to history.now)
        drawn(own("2026-03-01", null)) shouldBe (at("2026-03-01T00:00:00Z") to history.now)
        // one day, today, and the last ones
        drawn(own("2026-06-10", "2026-06-10")) shouldBe (at("2026-06-10T00:00:00Z") to endOf("2026-06-10"))
        drawn(own("2026-11-24", "2026-11-24")) shouldBe (at("2026-11-24T00:00:00Z") to history.now)
        drawn(ValueRange.Own(TimePeriod(lastNRange = LastNTimeRange(6, IntervalType.WEEK)))) shouldBe
            (at("2026-10-13T12:00:00Z") to history.now)
        // a month, from the day the app's start on
        val june = ValueRange.Own(TimePeriod(month = Month.fromMonthValue(6), year = 2026))
        history.shown(june, null, Eur, startDayOfMonth = 25, Utc, Now).dates shouldBe
            FromToTimeRange(at("2026-06-25T00:00:00Z"), endOf("2026-07-24"))
    }

    @Test
    fun `before the first update, or after now, there's nothing to draw, and its dates stay as they were picked`() {
        val history = valuedOn("2026-02-10", "2026-11-20")

        shown(history, own("2025-03-01", "2025-06-30")).run {
            graph.shouldBeNull()
            dates shouldBe FromToTimeRange(at("2025-03-01T00:00:00Z"), endOf("2025-06-30"))
            finding shouldBe TooFew(updates = 0)
        }
        shown(history, own(null, "2025-06-30")).run {
            graph.shouldBeNull()
            dates shouldBe FromToTimeRange(null, endOf("2025-06-30"))
        }
        shown(history, own("2026-12-01", null)).run {
            graph.shouldBeNull()
            dates shouldBe FromToTimeRange(at("2026-12-01T00:00:00Z"), null)
            finding shouldBe TooFew(updates = 0)
        }
    }

    @Test
    fun `after the last update there's its line, and nothing to say`() {
        val shown = shown(valuedOn("2026-02-10", "2026-06-10"), own("2026-06-20", "2026-07-10"))

        shown.graph.shouldNotBeNull().value.single().points.map { it.amount } shouldBe listOf(1_000.0, 1_000.0)
        shown.finding shouldBe TooFew(updates = 0)
    }

    @Test
    fun `all of it says the return a year, and without one the whole gain since the first money moved`() {
        // given: 1,000 in on February 1, 200 of it cash at first, and 500 in June
        val history = history(
            moves = listOf(move("2026-02-01", 1_000.0), move("2026-06-01", 500.0)),
            updates = listOf(update("2026-02-10", 810.0, cash = 200.0), update("2026-11-20", 1_430.0, cash = 150.0)),
        )

        // then
        shown(history, ValueRange.All).finding shouldBe
            Gained(80.0, since = at("2026-02-01"), until = null, invested = 1_350.0)
        shown(history, ValueRange.All, yearly = 0.054).finding shouldBe Yearly(0.054, asOf = at("2026-11-20"))
    }

    @Test
    fun `the return a year is said in whole percent, and which way it went`() {
        Yearly(0.106, Instant.EPOCH).run { percent to lost } shouldBe (11 to false)
        Yearly(-0.041, Instant.EPOCH).run { percent to lost } shouldBe (4 to true)
        Yearly(-0.004, Instant.EPOCH).run { percent to lost } shouldBe (0 to true)
    }

    @Test
    fun `valued before any money moved, it gained since then, and what it was worth isn't a gain`() {
        val history = history(
            moves = listOf(move("2026-05-01", 300.0)),
            updates = listOf(update("2026-02-10", 5_000.0), update("2026-11-20", 5_420.0)),
        )

        shown(history, ValueRange.All).finding shouldBe
            Gained(120.0, since = at("2026-02-10"), until = null, invested = 300.0)
    }

    @Test
    fun `a range counts from the last update up to 31 days before it, or else from its first`() {
        // given: the last three months start on August 24, 31 days after July 24
        fun finding(before: String) = shown(
            history(
                moves = listOf(move("2026-01-01", 1_000.0), move("2026-08-01", 100.0), move("2026-10-01", 200.0)),
                updates = listOf(
                    update(before, 1_050.0),
                    update("2026-09-10", 1_170.0),
                    update("2026-11-20", 1_340.0),
                ),
            ),
            ValueRange.ThreeMonths,
        ).finding

        // then: from 50 gained to 40, or from 70
        finding("2026-07-24") shouldBe Gained(-10.0, since = at("2026-07-24"), until = null, invested = 300.0)
        finding("2026-07-23T23:59:59Z") shouldBe Gained(-30.0, since = at("2026-09-10"), until = null, invested = 200.0)
    }

    @Test
    fun `a range that ends before the last update says up to when, and what was taken out`() {
        val history = history(
            moves = listOf(move("2026-01-01", 1_000.0), move("2026-05-01", -400.0)),
            updates = listOf(update("2026-03-10", 1_050.0), update("2026-06-10", 700.0), update("2026-11-20", 720.0)),
        )

        shown(history, own("2026-03-01", "2026-06-30")).finding shouldBe
            Gained(50.0, since = at("2026-03-10"), until = at("2026-06-10"), invested = -400.0)
    }

    @Test
    fun `one update alone in a range is too few, but with one just before it a gain is counted`() {
        // given
        val history = valuedOn("2026-02-10", "2026-05-20", "2026-06-10", "2026-11-20")

        // then
        shown(history, own("2026-11-01", "2026-11-30")).finding shouldBe TooFew(updates = 1)
        shown(history, own("2026-06-10", "2026-06-10")).finding shouldBe
            Gained(0.0, since = at("2026-05-20"), until = at("2026-06-10"), invested = 0.0)
        // the first one of all, where the range is cut to it
        shown(history, own("2026-01-01", "2026-03-01")).finding shouldBe TooFew(updates = 1)
        shown(history, own("2026-08-01", "2026-09-01")).finding shouldBe TooFew(updates = 0)
    }

    private fun shown(
        history: ValueHistory,
        range: ValueRange,
        clock: FixedTimeProvider = Now,
        yearly: Double? = null,
    ) = history.shown(range, yearly, Eur, startDayOfMonth = 1, StandardTimeConverter(clock), clock)

    // 1,000 put in on New Year's Day of 2024, still that on each of these days.
    private fun valuedOn(vararg days: String) =
        history(listOf(move("2024-01-01", 1_000.0)), days.map { update(it, 1_000.0) })

    private fun own(from: String?, to: String?) = ValueRange.Own(period(from, to))

    private fun endOf(day: String): Instant = Instant.parse("${day}T23:59:59.999999999Z")

    private companion object {
        val Eur = NivyCurrency.fromCode("EUR")
    }
}
