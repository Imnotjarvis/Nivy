package com.nivy.transactions.investment

import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.StandardTimeConverter
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.transactions.investment.HistorySample.Tiny
import com.nivy.transactions.investment.HistorySample.clock
import com.nivy.transactions.investment.HistorySample.history
import com.nivy.transactions.investment.HistorySample.move
import com.nivy.transactions.investment.HistorySample.update
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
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

        years.map { it.first to it.last } shouldBe listOf(2026 to 2026, 2025 to 2025, 2024 to 2024, 2023 to 2023)
        years.map { it.gained } shouldBe listOf(150.0, -90.0, 110.0, 80.0)
        returned(years, 0.0590352, -0.0419758, 0.0773049, 0.08)
        years.map { it.running } shouldBe listOf(true, false, false, false)
        years.forEach {
            it.yearly shouldBe false
            it.upTo.shouldBeNull()
            it.missing.shouldBeEmpty()
        }
    }

    @Test
    fun `a year without an update near its end goes with the next, as a return a year`() {
        val years = years(
            moves = FourYears,
            updates = listOf(
                update("2023-12-28", 1_080.0),
                // neither is in December 2024 or in January
                update("2024-11-30", 1_700.0),
                update("2025-02-01", 1_720.0),
                update("2025-12-28", 2_300.0),
                update("2026-11-20", 2_750.0),
            ),
        )

        years.map { Triple(it.first, it.last, it.missing) } shouldBe listOf(
            Triple(2026, 2026, emptyList()),
            Triple(2024, 2025, listOf(2024)),
            Triple(2023, 2023, emptyList()),
        )
        years[1].gained shouldBe 20.0
        years[1].yearly shouldBe true
        returned(years, 0.0590352, 0.0057830, 0.08)
    }

    @Test
    fun `valued long after the first transfers, the years until then are one`() {
        val years = years(
            moves = FourYears,
            updates = listOf(update("2025-12-28", 2_300.0), update("2026-11-20", 2_750.0)),
        )

        years.map { Triple(it.first, it.last, it.missing) } shouldBe
            listOf(Triple(2026, 2026, emptyList()), Triple(2023, 2025, listOf(2023, 2024)))
        years[1].gained shouldBe 100.0
        returned(years, 0.0590352, 0.0234502)
        years[1].yearly shouldBe true
    }

    @Test
    fun `years together that come to less than one have the return of all of it`() {
        // given: in since September, and still on May 15
        val years = years(
            moves = listOf(move("2025-09-01", 1_000.0)),
            updates = listOf(update("2025-10-01", 1_010.0), update("2026-05-15", 1_060.0)),
            clock = clock("2026-06-15T12:00"),
        )

        years.single().run {
            first to last shouldBe (2025 to 2026)
            missing shouldBe listOf(2025)
            running shouldBe true
            yearly shouldBe false
            gained shouldBe 60.0
            returned shouldBe (0.06 plusOrMinus Tiny)
        }
    }

    @Test
    fun `a finished year without a later update says up to when, and this one isn't there`() {
        val years = years(
            moves = listOf(move("2024-02-01", 1_000.0)),
            updates = listOf(update("2024-12-20", 1_050.0), update("2025-06-14", 1_155.0)),
        )

        years.map { it.first to it.last } shouldBe listOf(2025 to 2025, 2024 to 2024)
        years.map { it.upTo } shouldBe listOf(LocalDate.of(2025, 6, 14), null)
        years.map { it.running } shouldBe listOf(false, false)
        returned(years, 0.1, 0.05)

        // also after a year it goes with, which has nothing near its end
        years(
            moves = listOf(move("2024-02-01", 1_000.0)),
            updates = listOf(update("2024-03-20", 1_050.0), update("2025-06-14", 1_155.0)),
        ).single().run {
            first to last shouldBe (2024 to 2025)
            missing shouldBe listOf(2024)
            upTo shouldBe LocalDate.of(2025, 6, 14)
        }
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

        // then: January 3 is nearer than December 28, and December 31 than January 1 in the evening
        gainedIn2024("2024-12-28", "2025-01-03") shouldBe listOf(2024 to 20.0)
        gainedIn2024("2024-12-28", "2025-01-05") shouldBe listOf(2024 to 10.0)
        gainedIn2024("2024-12-31", "2025-01-01T20:00:00Z") shouldBe listOf(2024 to 10.0)
        gainedIn2024("2025-01-01", "2025-01-02", "2025-01-03") shouldBe listOf(2024 to 10.0)
        // the first and the last day it can be, and those next to them
        gainedIn2024("2024-12-01T00:00:00Z") shouldBe listOf(2024 to 10.0)
        gainedIn2024("2024-11-30T23:59:59Z") shouldBe listOf(2025 to 500.0)
        gainedIn2024("2025-01-31T23:59:59Z") shouldBe listOf(2024 to 10.0)
        gainedIn2024("2025-02-01T00:00:00Z") shouldBe listOf(2025 to 500.0)
    }

    @Test
    fun `years are the phone's time zone's`() {
        // given: the evening of November 30 in New York, December 1 in UTC
        val newYork = clock("2026-01-10T12:00", "America/New_York")
        val moves = listOf(move("2024-02-01", 1_000.0))
        val updates = listOf(update("2024-12-01T03:00:00Z", 1_010.0), update("2025-12-31", 1_050.0))

        // then
        years(moves, updates, newYork).map { it.first to it.last } shouldBe listOf(2024 to 2025)
        years(moves, updates, clock("2026-01-10T12:00")).map { it.first to it.last } shouldBe
            listOf(2025 to 2025, 2024 to 2024)
    }

    @Test
    fun `this year runs to its last day, and starts with its first update`() {
        // given
        val moves = listOf(move("2025-02-01", 1_000.0))
        val updates = listOf(update("2025-12-28", 1_050.0), update("2026-12-28", 1_100.0))
        fun running(local: String, all: List<ValueUpdate> = updates) =
            years(moves, all, clock(local)).map { it.last to it.running }

        // then: late in December it's still running, and in January finished, with nothing yet in the new one
        running("2026-12-29T12:00") shouldBe listOf(2026 to true, 2025 to false)
        running("2027-01-02T12:00") shouldBe listOf(2026 to false, 2025 to false)
        // an update in January ends the year before, where it's nearer, and starts this one
        running("2027-01-02T12:00", updates + update("2027-01-02", 1_120.0)) shouldBe
            listOf(2026 to false, 2025 to false)
        running("2027-02-20T12:00", updates + update("2027-01-02", 1_120.0) + update("2027-02-20", 1_130.0)) shouldBe
            listOf(2027 to true, 2026 to false, 2025 to false)
    }

    @Test
    fun `an account valued before any money moved starts there, with nothing to say of a year at its end`() {
        val years = years(
            moves = listOf(move("2025-06-01", 600.0)),
            updates = listOf(
                update("2024-12-20", 5_000.0),
                update("2025-12-20", 5_600.0),
                update("2026-11-20", 6_160.0),
            ),
        )

        years.map { it.first to it.last } shouldBe listOf(2026 to 2026, 2025 to 2025)
        years.map { it.gained } shouldBe listOf(560.0, 0.0)
        returned(years, 0.1, 0.0)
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
        // 1.1 to the power of 365 days over the 182 it was in
        years[1].returned shouldBe (0.2106338 plusOrMinus Tiny)
        years[2].returned shouldBe -1.0
    }

    @Test
    fun `the bars are on one scale with zero in it`() {
        fun bars(vararg returns: Double?) = returns.map {
            YearReturn(2025, 2025, persistentListOf(), running = false, upTo = null, gained = 0.0, it, yearly = false)
        }.bars()

        bars(0.3, -0.1, null, 0.1) shouldBe
            listOf(ReturnBar(0.25f, 1f), ReturnBar(0f, 0.25f), null, ReturnBar(0.25f, 0.5f))
        bars(0.2, 0.1) shouldBe listOf(ReturnBar(0f, 1f), ReturnBar(0f, 0.5f))
        bars(-0.2, -0.1) shouldBe listOf(ReturnBar(0f, 1f), ReturnBar(0.5f, 1f))
        bars(0.0, 0.0) shouldBe listOf(ReturnBar(0f, 0f), ReturnBar(0f, 0f))
        bars(null, null) shouldBe listOf(null, null)
    }

    private fun years(moves: List<Move>, updates: List<ValueUpdate>, clock: FixedTimeProvider = Now) =
        history(moves, updates, clock).yearReturns(StandardTimeConverter(clock))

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
