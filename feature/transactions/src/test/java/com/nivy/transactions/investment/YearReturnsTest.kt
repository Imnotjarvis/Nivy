package com.nivy.transactions.investment

import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.StandardTimeConverter
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.transactions.investment.HistorySample.Tiny
import com.nivy.transactions.investment.HistorySample.clock
import com.nivy.transactions.investment.HistorySample.history
import com.nivy.transactions.investment.HistorySample.move
import com.nivy.transactions.investment.HistorySample.update
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDate

/** An investment's return by year. The rates were worked out apart from the code. */
class YearReturnsTest {

    @Test
    fun `each year is from the update near its start to the one near its end, this one to the last`() {
        val years = years(
            moves = FourYears,
            updates = listOf(
                update("2023-12-28", 1_080.0),
                update("2025-01-03", 1_790.0),
                update("2025-12-28", 2_300.0),
                update("2026-11-20", 2_750.0),
            ),
        )

        years.named() shouldBe listOf(2026 to 2026, 2025 to 2025, 2024 to 2024, 2023 to 2023)
        years.map { it.gained } shouldBe listOf(150.0, -90.0, 110.0, 80.0)
        returned(years, 0.0590352, -0.0419758, 0.0773049, 0.08)
        years.map { it.running } shouldBe listOf(true, false, false, false)
        years.none { it.yearly || it.upTo != null } shouldBe true
    }

    @Test
    fun `a year without an update near its end goes with the next, as a return a year`() {
        // given: neither of the two in between is in December 2024 or in January
        val updates = listOf(
            update("2023-12-28", 1_080.0),
            update("2024-11-30", 1_700.0),
            update("2025-02-01", 1_720.0),
            update("2025-12-28", 2_300.0),
            update("2026-11-20", 2_750.0),
        )

        // then
        val years = years(FourYears, updates)
        years.named() shouldBe listOf(2026 to 2026, 2024 to 2025, 2023 to 2023)
        years.map { it.yearly } shouldBe listOf(false, true, false)
        years[1].gained shouldBe 20.0
        returned(years, 0.0590352, 0.0057830, 0.08)
        // and so do two of them, from the first money in
        years(FourYears, updates.takeLast(2)).named() shouldBe listOf(2026 to 2026, 2023 to 2025)
    }

    @Test
    fun `years together that come to less than one have the return of all of it`() {
        // given: in since September, and still on May 15
        val year = years(
            moves = listOf(move("2025-09-01", 1_000.0)),
            updates = listOf(update("2025-10-01", 1_010.0), update("2026-05-15", 1_060.0)),
            clock = clock("2026-06-15T12:00"),
        ).single()

        year shouldBe YearReturn(2025, 2026, running = true, upTo = null, 60.0, year.returned, yearly = false)
        returned(listOf(year), 0.06)
    }

    @Test
    fun `a finished year without a later update says up to when, and this one isn't there`() {
        val moves = listOf(move("2024-02-01", 1_000.0))
        val last = update("2025-06-14", 1_155.0)

        val years = years(moves, listOf(update("2024-12-20", 1_050.0), last))
        years.named() shouldBe listOf(2025 to 2025, 2024 to 2024)
        years.map { it.upTo } shouldBe listOf(LocalDate.of(2025, 6, 14), null)
        years.none { it.running } shouldBe true
        returned(years, 0.1, 0.05)

        // also after a year it goes with, which has nothing near its end
        years(moves, listOf(update("2024-03-20", 1_050.0), last)).map { Triple(it.first, it.last, it.upTo) } shouldBe
            listOf(Triple(2024, 2025, LocalDate.of(2025, 6, 14)))
    }

    @Test
    fun `a year ends at the nearest update of its December and the January after`() {
        // given: the gain at 2024's end, 10 more at each update
        fun gainedIn2024(vararg days: String): List<Pair<Int, Double>> = years(
            moves = listOf(move("2024-02-01", 1_000.0)),
            updates = days.mapIndexed { index, day -> update(day, 1_010.0 + index * 10) } +
                update("2025-12-31", 1_500.0),
            clock = clock("2026-01-10T12:00"),
        ).filter { it.first == 2024 }.map { it.last to it.gained }

        // then
        gainedIn2024("2024-12-28", "2025-01-03") shouldBe listOf(2024 to 20.0)
        gainedIn2024("2024-12-28", "2025-01-05") shouldBe listOf(2024 to 10.0)
        // of two on one day, or on two as near, the last
        gainedIn2024("2024-12-28", "2024-12-28") shouldBe listOf(2024 to 20.0)
        gainedIn2024("2025-01-03T08:00:00Z", "2025-01-03T18:00:00Z") shouldBe listOf(2024 to 20.0)
        gainedIn2024("2024-12-31", "2025-01-01T18:00:00Z") shouldBe listOf(2024 to 20.0)
        // the first and the last day it can be, and those next to them
        gainedIn2024("2024-12-01T00:00:00Z") shouldBe listOf(2024 to 10.0)
        gainedIn2024("2024-11-30T23:59:59Z") shouldBe listOf(2025 to 500.0)
        gainedIn2024("2025-01-31T23:59:59Z") shouldBe listOf(2024 to 10.0)
        gainedIn2024("2025-02-01T00:00:00Z") shouldBe listOf(2025 to 500.0)
    }

    @Test
    fun `years are the phone's time zone's`() {
        // given: the evening of November 30 in New York, December 1 in UTC
        fun yearsIn(zone: String) = years(
            moves = listOf(move("2024-02-01", 1_000.0)),
            updates = listOf(update("2024-12-01T03:00:00Z", 1_010.0), update("2025-12-31", 1_050.0)),
            clock = clock("2026-01-10T12:00", zone),
        ).named()

        // then
        yearsIn("America/New_York") shouldBe listOf(2024 to 2025)
        yearsIn("UTC") shouldBe listOf(2025 to 2025, 2024 to 2024)
    }

    @Test
    fun `this year runs to its last day, and starts with its first update`() {
        // given
        fun running(local: String, vararg inJanuary: ValueUpdate) = years(
            moves = listOf(move("2025-02-01", 1_000.0)),
            updates = listOf(update("2025-12-28", 1_050.0), update("2026-12-28", 1_100.0)) + inJanuary,
            clock = clock(local),
        ).map { it.last to it.running }

        // then: late in December it's still running, and in January finished, with nothing yet in the new one
        running("2026-12-29T12:00") shouldBe listOf(2026 to true, 2025 to false)
        running("2027-01-02T12:00") shouldBe listOf(2026 to false, 2025 to false)
        // an update in January ends the year before, where it's nearer, and starts this one
        val first = update("2027-01-02", 1_120.0)
        running("2027-01-02T12:00", first) shouldBe listOf(2026 to false, 2025 to false)
        running("2027-02-20T12:00", first, update("2027-02-20", 1_130.0)) shouldBe
            listOf(2027 to true, 2026 to false, 2025 to false)
    }

    @Test
    fun `an account that starts near a year's end has nothing to say of that year`() {
        // given: valued before any money moved
        val valued = years(
            moves = listOf(move("2025-06-01", 600.0)),
            updates = listOf(update("2024-12-20", 5_000.0), update("2025-12-20", 5_600.0)),
        )
        // and an hour after it
        val putIn = years(
            moves = listOf(move("2024-12-28T09:00:00Z", 1_000.0)),
            updates = listOf(update("2024-12-28", 1_000.0), update("2025-12-28", 1_080.0)),
        )

        // then
        (valued + putIn).named() shouldBe listOf(2025 to 2025, 2025 to 2025)
        (valued + putIn).map { it.gained } shouldBe listOf(0.0, 80.0)
        returned(valued + putIn, 0.0, 0.08)
    }

    @Test
    fun `everything lost, everything taken out, and a year with nothing in it`() {
        // given: 1,000 lost in 2023; 1,000 put in and 1,100 taken out half way through 2024; nothing in 2025
        val years = years(
            moves = listOf(move("2023-01-01", 1_000.0), move("2024-01-01", 1_000.0), move("2024-07-01", -1_100.0)),
            updates = listOf(update("2023-12-31", 0.0), update("2024-12-31", 0.0), update("2025-12-31", 0.0)),
        )

        years.map { it.gained } shouldBe listOf(0.0, 100.0, -1_000.0)
        years[0].returned.shouldBeNull()
        returned(years.drop(1), 0.1, -1.0)
    }

    @Test
    fun `all of it sold early in a year returned what it did until then`() {
        // given: 1,000 at the end of 2024, sold for 1,030 on January 20, which wait as cash
        fun returnedWith(cashInDecember: Double) = years(
            moves = listOf(move("2024-01-10", 1_000.0)),
            updates = listOf(
                update("2024-12-31", 1_000.0),
                update("2025-01-20", 0.0, cash = 1_030.0),
                update("2025-12-28", 0.0, cash = cashInDecember),
            ),
        )

        // then: with the interest on the cash, or a fee
        returned(returnedWith(cashInDecember = 1_030.0), 0.03, 0.0)
        returned(returnedWith(cashInDecember = 1_030.5), 0.0305, 0.0)
        returned(returnedWith(cashInDecember = 1_029.5), 0.0295, 0.0)
    }

    @Test
    fun `a year with nothing but cash has no return, only what the cash gained or lost`() {
        // given: 1,000 waiting as cash since 2024, less a fee and with interest in 2025, and a fee in 2026
        val years = years(
            moves = listOf(move("2024-01-10", 1_000.0)),
            updates = listOf(
                update("2024-12-31", 0.0, cash = 1_000.0),
                update("2025-06-30", 0.0, cash = 999.0),
                update("2025-12-31", 0.0, cash = 1_003.0),
                update("2026-06-30", 0.0, cash = 1_002.0),
            ),
        )

        years.map { it.gained } shouldBe listOf(-1.0, 3.0, 0.0)
        years.take(2).forEach { it.returned.shouldBeNull() }
    }

    @Test
    fun `the months between all of it sold and more put in don't count`() {
        // given: 1,000 at the end of 2024, sold for 1,030 on January 20, and 1,000 put in on December 1
        val years = years(
            moves = listOf(move("2024-01-10", 1_000.0), move("2025-01-20", -1_030.0), move("2025-12-01", 1_000.0)),
            updates = listOf(update("2024-12-31", 1_000.0), update("2025-01-21", 0.0), update("2025-12-28", 1_005.0)),
        )

        // then: 35 gained in 47 days
        returned(years, 0.0356091, 0.0)
    }

    private fun years(moves: List<Move>, updates: List<ValueUpdate>, clock: FixedTimeProvider = Now) =
        history(moves, updates, clock).yearReturns(StandardTimeConverter(clock))

    private fun List<YearReturn>.named() = map { it.first to it.last }

    private fun returned(years: List<YearReturn>, vararg rates: Double) {
        years.size shouldBe rates.size
        years.zip(rates.toList()).forEach { (year, rate) -> year.returned shouldBe (rate plusOrMinus Tiny) }
    }

    private companion object {
        // 1,000 in February 2023, 600 in June of the next two years and 300 in March 2026.
        val FourYears = listOf(
            move("2023-02-01", 1_000.0),
            move("2024-06-01", 600.0),
            move("2025-06-01", 600.0),
            move("2026-03-01", 300.0),
        )
    }
}
