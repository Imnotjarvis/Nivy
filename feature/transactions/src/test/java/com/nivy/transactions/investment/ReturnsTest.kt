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
import io.kotest.matchers.nulls.shouldNotBeNull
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
    fun `money moved counts for the time it was in`() {
        // 150 gained on 1,000 for a year and 1,000 for half of one
        returned(1_000.0, move("2025-07-02", 1_000.0), closing = 2_150.0) shouldBe (0.1007133 plusOrMinus Tiny)
        // and on 2,000, less from April on
        returned(2_000.0, move("2025-04-01", -500.0), closing = 1_650.0) shouldBe (0.0921709 plusOrMinus Tiny)
    }

    @Test
    fun `nothing gained is 0, and everything lost is all of it`() {
        // 0.1 three times is a hair over 0.3
        returned(0.1, move("2025-07-02", 0.1), move("2025-08-02", 0.1), closing = 0.3) shouldBe 0.0
        returned(1_000.0, move("2025-07-02", 500.0), closing = 0.0) shouldBe -1.0
        yearly(-1.0, at("2025-01-01"), at("2026-12-01")) shouldBe -1.0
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
    }

    @Test
    fun `the return a year is since the first money in, up to the last update`() {
        // given: 5,000 put in since the last update, which haven't gained anything yet
        val history = history(
            moves = listOf(
                move("2024-03-01", 2_000.0),
                move("2024-09-01", 500.0),
                move("2025-06-01", -300.0),
                move("2026-10-01", 5_000.0),
            ),
            updates = listOf(update("2024-12-20", 2_600.0), update("2026-03-10", 2_600.0)),
        )

        // then: 400 gained in two years
        history.yearlyReturn(Utc) shouldBe (0.0839103 plusOrMinus Tiny)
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
        // given: valued at 10, and the transfer added at 10.05
        val transfer = move("2025-01-01T10:05:00Z", 1_000.0)
        fun yearlyWith(vararg moves: Move, cash: Double) = history(
            moves = listOf(transfer) + moves,
            updates = listOf(update("2025-01-01", 1_000.0), update("2026-01-01", 1_100.0, cash)),
        ).yearlyReturn(Utc)

        // then: 100 gained on 1,000, not 900 lost on 2,000, also beside cash that waited
        yearlyWith(cash = 0.0) shouldBe (0.1000718 plusOrMinus 1e-5)
        yearlyWith(move("2025-02-01", 5_000.0), cash = 5_000.0) shouldBe (0.1000718 plusOrMinus 1e-5)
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

        // then: 100 were from January on, and the other 50 only from March on
        history.returned() shouldBe (0.0475258 plusOrMinus Tiny)
    }

    @Test
    fun `cash an update finds waited since it was moved in`() {
        // given: 1,000 invested, and 5,000 moved in on February 1 that are still cash at the year's end
        val year = history(
            moves = listOf(move("2024-12-30", 1_000.0), move("2025-02-01", 5_000.0)),
            updates = listOf(update("2024-12-31", 1_000.0), update("2025-12-31", 1_100.0, cash = 5_000.0)),
        )
        // and 10,000 moved in a year before an account's first update, which finds 4,000 of them
        val first = history(
            moves = listOf(move("2025-01-05", 10_000.0)),
            updates = listOf(update("2026-01-05", 6_600.0, cash = 4_000.0)),
        )

        // then: 100 gained on 1,000, and 600 on 6,000
        year.yearReturns(Utc).first().returned shouldBe (0.1 plusOrMinus Tiny)
        year.yearlyReturn(Utc) shouldBe (0.0997852 plusOrMinus Tiny)
        first.yearlyReturn(Utc) shouldBe (0.1000718 plusOrMinus Tiny)
    }

    @Test
    fun `the latest money moved in is what waited, less what was taken out again`() {
        // given: 700 of cash, when the 300 of May were taken out in June
        val history = history(
            moves = listOf(
                move("2025-01-10", 1_000.0),
                move("2026-02-01", 600.0),
                move("2026-04-01", 500.0),
                move("2026-05-01", 300.0),
                move("2026-06-01", -300.0),
            ),
            updates = listOf(update("2025-12-31", 1_000.0), update("2026-10-31", 1_500.0, cash = 700.0)),
        )

        // and 5,000 of it, moved in after 600 were taken out of the 1,000 invested
        val after = history(
            moves = listOf(move("2025-01-10", 1_000.0), move("2026-02-01", -600.0), move("2026-05-01", 5_000.0)),
            updates = listOf(update("2025-12-31", 1_000.0), update("2026-10-31", 450.0, cash = 5_000.0)),
        )

        // then: the 500 of April waited, and 200 of February's 600
        history.returned() shouldBe (0.0720842 plusOrMinus Tiny)
        // and all of the 5,000
        after.returned() shouldBe (0.1072787 plusOrMinus Tiny)
    }

    @Test
    fun `what's moved in once the cash ran out waits too, returning nothing`() {
        // given: 300 invested beside 700 of cash, and 900 taken out
        fun returnedWith(vararg moves: Move) = history(
            moves = listOf(move("2024-06-01", 1_000.0), move("2025-03-01", -900.0)) + moves,
            updates = listOf(update("2024-12-31", 300.0, cash = 700.0), update("2025-12-31", 110.0)),
        ).returned().shouldNotBeNull()

        // then: 5,000 moved in and out again, never invested, change nothing
        returnedWith(move("2025-04-01", 5_000.0), move("2025-09-01", -5_000.0)) shouldBe
            (returnedWith() plusOrMinus Tiny)
    }

    @Test
    fun `beside cash that waited as expected, a large gain is taken as it is`() {
        // given: 1,000 more than doubled, and 5,000 moved in beside 100 of cash, all still there
        val history = history(
            moves = listOf(move("2024-06-01", 1_100.0), move("2025-07-01", 5_000.0)),
            updates = listOf(
                update("2024-12-31", 1_000.0, cash = 100.0),
                update("2025-12-31", 2_200.0, cash = 5_100.0),
            ),
        )

        // then
        history.returned() shouldBe (1.2 plusOrMinus Tiny)
    }

    @Test
    fun `cash that wasn't moved in comes from a sale, by the update that finds it`() {
        fun returnedWith(vararg moves: Move, value: Double) = history(
            moves = listOf(move("2025-01-10", 1_000.0)) + moves,
            updates = listOf(update("2025-12-31", 1_000.0), update("2026-10-31", value, cash = 500.0)),
        ).returned()

        returnedWith(value = 600.0) shouldBe (0.1 plusOrMinus Tiny)
        // and 300 of it with 200 moved in
        returnedWith(move("2026-07-01", 200.0), value = 880.0) shouldBe (0.18 plusOrMinus Tiny)
    }

    @Test
    fun `money moved in was invested when what's left can't have made the gain or the loss`() {
        // given: 1,000 moved in before an account's first update
        fun returnedWith(vararg moves: Move, value: Double, cash: Double) = history(
            moves = listOf(move("2026-01-10", 1_000.0)) + moves,
            updates = listOf(update("2026-10-31", value, cash)),
        ).run { returnBetween(opening(Utc), standing(0), Utc, overYears = false)?.rate }

        // and 5,000 moved in after most of 10,000 were taken out, or all of it at a loss
        fun returnedAfter(takenOut: Double, value: Double) = history(
            moves = listOf(move("2024-06-01", 10_000.0), move("2025-01-02", -takenOut), move("2025-02-01", 5_000.0)),
            updates = listOf(update("2024-12-31", 10_000.0), update("2025-12-31", value, cash = 5_000.0)),
        ).returned()

        // then: with all of it sold at a gain or at a loss
        returnedWith(value = 0.0, cash = 1_300.0) shouldBe (0.3 plusOrMinus Tiny)
        returnedWith(value = 0.0, cash = 990.0) shouldBe (-0.01 plusOrMinus Tiny)
        // with all but the gain sold, less a fee of 1.50 or not
        returnedWith(value = 300.0, cash = 1_000.0) shouldBe (0.3 plusOrMinus Tiny)
        returnedWith(value = 300.0, cash = 998.5) shouldBe (0.2985 plusOrMinus Tiny)
        // with most of it sold, also beside 10,000 that were in for a day
        returnedWith(value = 9.0, cash = 891.0) shouldBe (-0.1 plusOrMinus Tiny)
        returnedWith(value = 400.0, cash = 750.0) shouldBe (0.15 plusOrMinus Tiny)
        returnedWith(move("2026-06-05", 10_000.0), move("2026-06-06", -10_000.0), value = 110.0, cash = 990.0) shouldBe
            (0.0967112 plusOrMinus Tiny)
        // with 100 left before it, which can't have become 508
        returnedAfter(takenOut = 9_900.0, value = 508.0) shouldBe (0.0867839 plusOrMinus Tiny)
        // and where what's left can have made it, or there's none to make, the cash only waited
        returnedWith(value = 350.0, cash = 750.0) shouldBe (0.4 plusOrMinus Tiny)
        returnedWith(value = 0.0, cash = 1_000.0).shouldBeNull()
        returnedAfter(takenOut = 9_500.0, value = 0.0) shouldBe (-0.05 plusOrMinus Tiny)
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

    // What was returned from the first of two updates to the second.
    private fun ValueHistory.returned(): Double? =
        returnBetween(standing(0), standing(1), Utc, overYears = false)?.rate

    // What was returned in 2025, to January 1 of the next year.
    private fun returned(opening: Double, vararg flows: Move, closing: Double): Double? =
        periodReturn(opening, flows.toList(), closing, from = at("2025-01-01"), to = at("2026-01-01"))
}
