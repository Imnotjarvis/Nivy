package com.nivy.transactions.investment

import com.nivy.base.time.impl.StandardTimeConverter
import com.nivy.transactions.investment.HistorySample.Tiny
import com.nivy.transactions.investment.HistorySample.Utc
import com.nivy.transactions.investment.HistorySample.at
import com.nivy.transactions.investment.HistorySample.clock
import com.nivy.transactions.investment.HistorySample.history
import com.nivy.transactions.investment.HistorySample.move
import com.nivy.transactions.investment.HistorySample.update
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test

/** What the money invested returned, over a period and a year. The rates were worked out apart from the code. */
class ReturnsTest {

    @Test
    fun `without money moved, it's what the value grew by, up or down`() {
        returned(1_000.0, closing = 1_100.0) shouldBe (0.1 plusOrMinus Tiny)
        returned(1_000.0, closing = 750.0) shouldBe (-0.25 plusOrMinus Tiny)
    }

    @Test
    fun `money put in half way through counts for the time it was in`() {
        // 150 gained on 1,000 for a year and 1,000 for half of one; then 120 lost
        returned(1_000.0, move("2025-07-02", 1_000.0), closing = 2_150.0) shouldBe (0.1007133 plusOrMinus Tiny)
        returned(1_000.0, move("2025-07-02", 1_000.0), closing = 1_880.0) shouldBe (-0.0793805 plusOrMinus Tiny)
    }

    @Test
    fun `money taken out counts until then`() {
        // 150 gained on 2,000, less from April on
        returned(2_000.0, move("2025-04-01", -500.0), closing = 1_650.0) shouldBe (0.0921709 plusOrMinus Tiny)
        // all of it out in July, at 10% more: 21% at that pace for all the year
        returned(1_000.0, move("2025-07-02", -1_100.0), closing = 0.0) shouldBe (0.2106338 plusOrMinus Tiny)
    }

    @Test
    fun `nothing gained is 0, and everything lost is all of it`() {
        returned(1_000.0, move("2025-07-02", 500.0), closing = 1_500.0) shouldBe 0.0
        returned(0.1, move("2025-07-02", 0.1), move("2025-08-02", 0.1), closing = 0.3) shouldBe 0.0
        returned(1_000.0, move("2025-07-02", 500.0), closing = 0.0) shouldBe -1.0
        yearly(-1.0, at("2025-01-01"), at("2026-12-01")) shouldBe -1.0
    }

    @Test
    fun `an account's first money counts from when it was put in`() {
        returned(0.0, move("2025-01-01", 1_000.0), closing = 1_100.0) shouldBe (0.1 plusOrMinus Tiny)
    }

    @Test
    fun `there's none when nothing was invested, nor when no rate gets there`() {
        returned(0.0, closing = 100.0).shouldBeNull()
        returned(0.0, move("2025-03-01", -50.0), closing = 0.0).shouldBeNull()
        // Taken out as it was put in, a minute before the end, and half of it lost on the way.
        returned(
            0.0,
            move("2025-01-01", 0.01),
            move("2026-01-01T09:59:00Z", 1_000.0),
            move("2026-01-01T09:59:00Z", -500.0),
            closing = 0.0,
        ).shouldBeNull()
        // All of it put in on the last day, and grown at once.
        returned(0.0, move("2026-01-01", 1_000.0), closing = 1_010.0).shouldBeNull()
        periodReturn(1_000.0, emptyList(), 1_100.0, from = at("2025-01-01"), to = at("2025-01-01")).shouldBeNull()
    }

    @Test
    fun `a year is 365 days and a quarter`() {
        yearly(0.1, at("2025-01-01"), at("2026-01-01")) shouldBe (0.1000718 plusOrMinus Tiny)
        yearly(0.21, at("2024-01-01"), at("2025-12-31T22:00:00Z")) shouldBe (0.1 plusOrMinus Tiny)
    }

    @Test
    fun `the return a year is since the first money in, up to the last update`() {
        // given
        val moves = listOf(move("2024-03-01", 2_000.0), move("2024-09-01", 500.0), move("2025-06-01", -300.0))
        val updates = listOf(update("2024-12-20", 2_600.0), update("2026-03-10", 2_600.0))

        // then: 400 gained in two years
        history(moves, updates).yearlyReturn(Utc) shouldBe (0.0839103 plusOrMinus Tiny)
        // Money put in since the last update hasn't gained anything yet.
        history(moves + move("2026-10-01", 5_000.0), updates).yearlyReturn(Utc) shouldBe (0.0839103 plusOrMinus Tiny)
    }

    @Test
    fun `it's there from a year to the day, in the phone's time zone`() {
        // given: from the evening of June 9 to that of June 9, 2026 in New York, June 10 in UTC
        val moves = listOf(move("2025-06-10T01:00:00Z", 1_000.0))
        val newYork = StandardTimeConverter(clock("2026-11-24T12:00", "America/New_York"))
        fun yearlyBy(time: String) = history(moves, listOf(update(time, 1_050.0))).yearlyReturn(newYork)

        // then
        yearlyBy("2026-06-09T03:00:00Z").shouldBeNull()
        yearlyBy("2026-06-09T22:00:00Z") shouldBe (0.05 plusOrMinus 1e-4)
    }

    @Test
    fun `an account valued before any money moved returns on what it was worth`() {
        // given: 5,000 there already, 1,000 put in a year later
        val history = history(
            moves = listOf(move("2025-11-01", 1_000.0)),
            updates = listOf(update("2024-11-01", 5_000.0), update("2026-11-01", 6_000.0)),
        )

        // then: nothing gained
        history.yearlyReturn(Utc) shouldBe 0.0
    }

    @Test
    fun `a value entered just before the first transfer of its day is of that money`() {
        // given: valued at 10, the transfer added at 10.05, and valued again
        val history = history(
            moves = listOf(move("2025-01-01T10:05:00Z", 1_000.0)),
            updates = listOf(
                update("2025-01-01", 1_000.0),
                update("2025-01-01T10:06:00Z", 1_000.0),
                update("2026-01-01", 1_100.0),
            ),
        )

        // then: 100 gained on 1,000, not 900 lost on 2,000
        history.yearlyReturn(Utc) shouldBe (0.1000718 plusOrMinus 1e-5)
    }

    @Test
    fun `cash an update finds spent was invested from as soon as it was there`() {
        // given: 1,000 in, all of it cash the day after, and all of it invested by the year's end
        val history = history(
            moves = listOf(move("2025-01-05", 1_000.0)),
            updates = listOf(update("2025-01-06", 0.0, cash = 1_000.0), update("2026-01-10", 1_100.0)),
        )
        val year = history.returnBetween(history.opening(Utc), history.standing(1), Utc, overYears = false)

        // then: 100 gained on 1,000, though the money invested steps up only at the update
        year?.rate shouldBe (0.1 plusOrMinus Tiny)
    }

    @Test
    fun `of the cash, what was needed later wasn't invested before then`() {
        // given: 100 of cash, 1,000 put in, 900 taken out again, and 150 of the 200 left invested
        val history = history(
            moves = listOf(
                move("2026-01-05", 600.0),
                move("2026-03-05", 1_000.0),
                move("2026-04-05", -900.0),
            ),
            updates = listOf(update("2026-01-10", 500.0, cash = 100.0), update("2026-06-05", 680.0, cash = 50.0)),
        )

        // then
        history.investedBetween(history.standing(0), history.standing(1)) shouldBe
            listOf(move("2026-01-10", 100.0), move("2026-03-05", 50.0))
    }

    @Test
    fun `while nothing is invested no time counts`() {
        // given: emptied by the end of a year, and 1,000 put in for the last 20 days of the next
        val history = history(
            moves = listOf(move("2024-02-01", 500.0), move("2024-06-01", -520.0), move("2025-12-08", 1_000.0)),
            updates = listOf(update("2024-12-31", 0.0), update("2025-12-28", 1_010.0)),
        )

        // then: 1% on it, not what that comes to in a year
        val year = history.returnBetween(history.standing(0), history.standing(1), Utc, overYears = true)
        year?.rate shouldBe (0.01 plusOrMinus Tiny)
        year?.yearly shouldBe false
    }

    // What was returned in 2025, to January 1 of the next year.
    private fun returned(opening: Double, vararg flows: Move, closing: Double): Double? =
        periodReturn(opening, flows.toList(), closing, from = at("2025-01-01"), to = at("2026-01-01"))
}
