package com.nivy.wallet.domain.pure.forecast

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.doubles.shouldBeBetween
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.random.Random

class ForecastTest {
    @Test
    fun `a band is the 8th, 50th and 92nd percentiles`() {
        // Between two values, as far along as the share falls.
        listOf(DoubleArray(11) { it.toDouble() }, doubleArrayOf(0.0, 10.0)).forEach { values ->
            val band = band(values)
            band.low shouldBe (0.8 plusOrMinus 1e-9)
            band.likely shouldBe (5.0 plusOrMinus 1e-9)
            band.high shouldBe (9.2 plusOrMinus 1e-9)
        }
    }

    @Test
    fun `each day ahead spends as a past day on its weekday did`() {
        // given four weeks in which only Mondays spend, 20 each
        val history = days(LocalDate.of(2026, 10, 12), 28).associateWith { day ->
            if (day.dayOfWeek == DayOfWeek.MONDAY) 20.0 else 0.0
        }

        // when the week from Monday the 9th runs
        val runs = simulateDays(history, days(LocalDate.of(2026, 11, 9), 7), Random(1))

        // then every run spends the 20 on Monday, and nothing after
        runs.size shouldBe ForecastRuns
        runs.forEach { it.toList() shouldBe List(7) { 20.0 } }
    }

    @Test
    fun `the last weeks count more than older ones`() {
        // given six weeks at 10 a day, then six at 30
        val history = days(LocalDate.of(2026, 8, 17), 84).withIndex()
            .associate { (index, day) -> day to if (index < 42) 10.0 else 30.0 }

        // when
        val firstDays = simulateDays(history, listOf(LocalDate.of(2026, 11, 9)), Random(2)).map { it[0] }

        // then the last six weeks weigh twice the six before: 30 two times in 3
        firstDays.average() shouldBe (70.0 / 3 plusOrMinus 1.0)
    }

    @Test
    fun `a simulation runs the same from the same seed`() {
        val history = days(LocalDate.of(2026, 10, 1), 39).associateWith { it.dayOfMonth.toDouble() }
        val ahead = days(LocalDate.of(2026, 11, 9), 21)

        simulateDays(history, ahead, Random(3)).map { it.toList() } shouldBe
            simulateDays(history, ahead, Random(3)).map { it.toList() }
    }

    @Test
    fun `months that always move alike draw a line, with no band`() {
        // when
        val bands = bandsByStep(simulateMonths(1_000.0, listOf(50.0, 50.0, 50.0), months = 3, Random(4)))

        // then
        bands shouldBe listOf(
            Band(1_050.0, 1_050.0, 1_050.0),
            Band(1_100.0, 1_100.0, 1_100.0),
            Band(1_150.0, 1_150.0, 1_150.0),
        )
    }

    @Test
    fun `a target is reached early, likely and late, as the runs reach it`() {
        // given ten runs that reach 100 in steps 1, 2, 2, 3, 3, 3, 3, 4 and 5, and one that never does
        val steps = listOf(1, 2, 2, 3, 3, 3, 3, 4, 5, null)
        val runs = steps.map { step ->
            DoubleArray(6) { index -> if (step != null && index + 1 >= step) 100.0 else 0.0 }
        }

        // then
        reach(runs, 100.0) shouldBe Reach(early = 1, likely = 3, late = 5)
        // With two in ten that never do, how late isn't known.
        reach(runs.dropLast(2) + runs.last() + runs.last(), 100.0) shouldBe Reach(early = 1, likely = 3, late = null)
        // With half of them that never do, it isn't likely reached.
        reach(runs.take(4) + List(6) { runs.last() }, 100.0).shouldBeNull()
    }

    @Test
    fun `a new level from a month on is a step`() {
        // when
        val shift = shift(listOf(100.0, 100.0, 100.0, 100.0, 100.0, 100.0, 200.0, 200.0, 200.0, 200.0, 200.0), 10.0)

        // then
        shift shouldBe Shift.Step(at = 6, before = 100.0, after = 200.0)
    }

    @Test
    fun `a steady move is a drift`() {
        // when
        val shift = shift((0..11).map { 100.0 + 10.0 * it }, 10.0)

        // then
        shift.shouldBeInstanceOf<Shift.Drift>()
        shift.perMonth shouldBe (10.0 plusOrMinus 1e-9)
        shift.before shouldBe (100.0 plusOrMinus 1e-9)
        shift.after shouldBe (210.0 plusOrMinus 1e-9)
    }

    @Test
    fun `a drift that comes to nothing ends at nothing, never below`() {
        // given spending that tapered off by the 8th month, and one still going at the last
        val gone = shift(listOf(300.0, 260.0, 200.0, 150.0, 110.0, 60.0, 20.0, 0.0, 0.0, 0.0, 0.0), 10.0)
        val fading = shift((0..10).map { 300.0 - 20.0 * it }, 10.0)

        // then
        gone.shouldBeInstanceOf<Shift.Drift>()
        gone.before shouldBe (260.45 plusOrMinus 0.01)
        gone.after shouldBe 0.0
        fading.shouldBeInstanceOf<Shift.Drift>()
        fading.after shouldBe (100.0 plusOrMinus 1e-9)
    }

    @Test
    fun `noise, a one-off and small moves aren't shifts`() {
        // A month of a big purchase among months alike.
        shift(listOf(100.0, 120.0, 90.0, 110.0, 100.0, 95.0, 105.0, 100.0, 1_200.0, 100.0, 98.0, 102.0), 10.0)
            .shouldBeNull()
        // Moves by less than the least, or less than a fifth.
        shift(listOf(100.0, 100.0, 100.0, 105.0, 105.0, 105.0), 10.0).shouldBeNull()
        shift(listOf(100.0, 100.0, 100.0, 115.0, 115.0, 115.0), 10.0).shouldBeNull()
        // Fewer than 6 months.
        shift(listOf(100.0, 100.0, 200.0, 200.0, 200.0), 10.0).shouldBeNull()
    }

    @Test
    fun `8 times in 10, the spending of the weeks ahead lands in its band`() {
        // given days that spend nothing 6 times in 10, and 5 to 60 otherwise
        val random = Random(5)
        fun day() = if (random.nextDouble() < 0.6) 0.0 else 5.0 + random.nextDouble() * 55.0

        // when the 3 weeks after 13 weeks of history are forecast, and then happen
        val landed = (1..Trials).count { trial ->
            val history = days(LocalDate.of(2026, 8, 10), 91).associateWith { day() }
            val ahead = days(LocalDate.of(2026, 11, 9), 21)
            val total = band(simulateDays(history, ahead, Random(trial)).map { it.last() }.toDoubleArray())
            ahead.sumOf { day() } in total.low..total.high
        }

        // then
        (landed.toDouble() / Trials).shouldBeBetween(0.75, 0.85, 0.0)
    }

    @Test
    fun `8 times in 10, the net worth 3 months on lands in its band`() {
        // given months that save 300 to 1,200, and lose 1,200 more one time in 7 or so
        val random = Random(6)
        fun month() = 300.0 + random.nextDouble() * 900.0 - if (random.nextDouble() < 0.15) 1_200.0 else 0.0

        // when 3 months after 12 are forecast, and then happen
        val landed = (1..Trials).count { trial ->
            val band = bandsByStep(simulateMonths(0.0, List(12) { month() }, months = 3, Random(trial))).last()
            (1..3).sumOf { month() } in band.low..band.high
        }

        // then
        (landed.toDouble() / Trials).shouldBeBetween(0.75, 0.85, 0.0)
    }

    @Test
    fun `a value far from the rest is capped at 5 deviations from the median`() {
        // given 11 months that saved about 300, and a car sold
        val months = listOf(300.0, 320.0, 280.0, 310.0, 290.0, 305.0, 295.0, 315.0, 285.0, 300.0, 310.0, 8_300.0)

        // when
        val capped = capped(months)

        // then: the median 302.5, the median deviation 10, a standard deviation's 14.83
        capped.dropLast(1) shouldBe months.dropLast(1)
        capped.last() shouldBe (302.5 + 5 * 1.4826 * 10.0 plusOrMinus 1e-9)
    }

    @Test
    fun `values that vary keep how they vary, and alike ones stay as they are`() {
        val varied = listOf(100.0, 250.0, 400.0, 550.0, 700.0, -300.0)
        val alike = listOf(100.0, 100.0, 100.0, 100.0, 5_000.0)

        capped(varied) shouldBe varied
        capped(alike) shouldBe alike
        capped(emptyList()) shouldBe emptyList()
    }

    @Test
    fun `8 times in 10, the net worth 3 months on lands in its band, months far from the rest capped`() {
        // given months that save 300 to 1,200, and lose 1,200 more one time in 7 or so
        val random = Random(6)
        fun month() = 300.0 + random.nextDouble() * 900.0 - if (random.nextDouble() < 0.15) 1_200.0 else 0.0

        // when 3 months after 12 are forecast, the 12 capped, and then happen
        val landed = (1..Trials).count { trial ->
            val past = capped(List(12) { month() })
            val band = bandsByStep(simulateMonths(0.0, past, months = 3, Random(trial))).last()
            (1..3).sumOf { month() } in band.low..band.high
        }

        // then
        (landed.toDouble() / Trials).shouldBeBetween(0.75, 0.85, 0.0)
    }

    @Test
    fun `a steady past closes this month as its rests did, then moves a month at a time`() {
        // given months that each gained 100, 370 of it after the point this month is at
        val runs = simulateCloses(1_000.0, List(6) { 370.0 }, List(6) { 100.0 }, months = 3, Random(7))

        // then this month's end, then each month's end after it
        runs.size shouldBe ForecastRuns
        runs.forEach { it.toList() shouldBe listOf(1_370.0, 1_470.0, 1_570.0, 1_670.0) }
    }

    @Test
    fun `with rests of nothing, this month ends where it is now`() {
        // given months that moved apart, but nothing after the point this month is at
        val changes = listOf(50.0, -120.0, 300.0, 80.0, 210.0, -40.0)

        // when
        val runs = simulateCloses(1_000.0, List(6) { 0.0 }, changes, months = 3, Random(8))

        // then
        runs.forEach { it.first() shouldBe 1_000.0 }
    }

    @Test
    fun `a payday still to come moves this month's end by as much as it brings`() {
        // given the same months, read once after their payday and once before it, 2,000 apart
        val changes = listOf(150.0, 90.0, 120.0, 60.0, 110.0, 100.0)
        val past = listOf(-580.0, -610.0, -600.0, -620.0, -590.0, -600.0)
        val toCome = past.map { it + 2_000.0 }

        // when the runs draw alike
        val afterPayday = simulateCloses(5_000.0, past, changes, months = 3, Random(9))
        val beforePayday = simulateCloses(5_000.0, toCome, changes, months = 3, Random(9))

        // then each run ends this month, and each month after, 2,000 higher
        afterPayday.zip(beforePayday).forEach { (after, before) ->
            after.indices.forEach { before[it] shouldBe (after[it] + 2_000.0 plusOrMinus 1e-6) }
        }
        afterPayday.map { it.first() }.average() shouldBe (5_000.0 - 600.0 plusOrMinus 30.0)
    }

    @Test
    fun `closes start below zero as they are, want a rest a month, and need months`() {
        // A net worth below zero isn't brought to zero.
        simulateCloses(-5_000.0, List(3) { 0.0 }, List(3) { 100.0 }, months = 2, Random(10))
            .forEach { it.toList() shouldBe listOf(-5_000.0, -4_900.0, -4_800.0) }
        shouldThrow<IllegalArgumentException> {
            simulateCloses(0.0, List(2) { 0.0 }, List(3) { 100.0 }, months = 2, Random(10))
        }
        simulateCloses(0.0, emptyList(), emptyList(), months = 2, Random(10)).shouldBeEmpty()
    }

    @Test
    fun `8 times in 10, the net worth 3 months after this one's end lands in its band`() {
        // given 30-day months with a payday of 1,000 to 1,300 on the 27th, days that spend 5 to 60
        // half the time, and a loss of 600 one time in 7 or so; today the 9th
        val random = Random(11)
        fun month() = DoubleArray(30) { index ->
            val spent = if (random.nextDouble() < 0.5) 5.0 + random.nextDouble() * 55.0 else 0.0
            val payday = if (index + 1 == Payday) 1_000.0 + random.nextDouble() * 300.0 else 0.0
            payday - spent - if (random.nextDouble() < 0.005) 600.0 else 0.0
        }
        fun rest(days: DoubleArray) = days.drop(Today).sum()

        // when 3 months after this one's end are forecast from 12, and then happen
        val landed = (1..Trials).count { trial ->
            val past = List(12) { month() }
            val runs = simulateCloses(0.0, past.map(::rest), past.map { it.sum() }, months = 3, Random(trial))
            val band = bandsByStep(runs).last()
            rest(month()) + (1..3).sumOf { month().sum() } in band.low..band.high
        }

        // then
        (landed.toDouble() / Trials).shouldBeBetween(0.75, 0.85, 0.0)
    }

    @Test
    fun `a card charge known later this month closes it that much lower, and the months after`() {
        // given 1,000 now, past months that moved nothing, and 400 bought on a card it charges later this month
        val charge = known(0 to KnownStep(cash = -400.0, income = 0.0, card = 400.0))

        // when
        val runs = simulateCloses(1_000.0, List(6) { 0.0 }, List(6) { 0.0 }, months = 3, Random(12), known = charge)

        // then
        runs.size shouldBe ForecastRuns
        runs.forEach { it.toList() shouldBe listOf(600.0, 600.0, 600.0, 600.0) }
    }

    @Test
    fun `a card charge known this month counts beyond what the past months' cards charged by then`() {
        // given months whose card charged 300 after the point this month is at, their rests -300
        val usual = InAndCharged(income = 0.0, card = 300.0)
        fun close(ahead: KnownAhead) =
            simulateCloses(1_000.0, List(6) { -300.0 }, List(6) { -300.0 }, months = 1, Random(13), known = ahead)
                .map { it.first() }.distinct().single()
        fun charge(card: Double) = known(0 to KnownStep(-card, 0.0, card), rest = usual, month = usual)

        // then: without one, with a known 300 as without it, and with a known 600 300 lower
        listOf(close(KnownAhead.None), close(charge(300.0)), close(charge(600.0))) shouldBe listOf(700.0, 700.0, 400.0)
    }

    @Test
    fun `a card charge known for a month ahead is its change when more than the past months' charges`() {
        // given months that each lost 500, all of it charged on cards
        val usual = InAndCharged(income = 0.0, card = 500.0)

        // when a card is to charge 1,200 next month, or 200
        val big = nextMonth(-500.0, known(1 to KnownStep(-1_200.0, 0.0, 1_200.0), month = usual))
        val small = nextMonth(-500.0, known(1 to KnownStep(-200.0, 0.0, 200.0), month = usual))

        // then: the 1,200 in full, the 200 within the usual 500
        listOf(big, small) shouldBe listOf(-1_200.0, -500.0)
    }

    @Test
    fun `money in entered ahead counts once, beyond what the past months brought in`() {
        // given months that each gained 2,000, all of it money in
        val usual = InAndCharged(income = 2_000.0, card = 0.0)

        // when next month's 2,000 is entered ahead, or 2,500
        val usualPay = nextMonth(2_000.0, known(1 to KnownStep(2_000.0, 2_000.0, 0.0), month = usual))
        val more = nextMonth(2_000.0, known(1 to KnownStep(2_500.0, 2_500.0, 0.0), month = usual))

        // then: the 2,000 once, the 2,500 in full
        listOf(usualPay, more) shouldBe listOf(2_000.0, 2_500.0)
    }

    @Test
    fun `the rest of what's known counts as it is, as once it's posted`() {
        // given 300 to go out later this month that's neither money in nor a card's charge, as a card-paid
        // transfer's paying side
        val out = known(0 to KnownStep(cash = -300.0, income = 0.0, card = 0.0))

        // when: now, and the day after it posts, 300 less now and nothing known
        val ahead = simulateCloses(1_000.0, List(6) { 200.0 }, List(6) { 100.0 }, months = 3, Random(16), known = out)
        val posted = simulateCloses(700.0, List(6) { 200.0 }, List(6) { 100.0 }, months = 3, Random(16))

        // then: 300 lower, the same closes both days
        listOf(ahead, posted).map { runs -> runs.map { it.toList() }.distinct().single() } shouldBe
            List(2) { listOf(900.0, 1_000.0, 1_100.0, 1_200.0) }
    }

    @Test
    fun `with nothing known the runs are as they were, and what's known draws nothing at random`() {
        // given months that moved apart, so that each run's draws and noise show
        val rests = listOf(-120.0, 340.0, 15.0, 260.0, -45.0, 180.0)
        val changes = listOf(50.0, -120.0, 300.0, 80.0, 210.0, -40.0)
        fun runs(ahead: KnownAhead) =
            simulateCloses(1_000.0, rests, changes, months = 3, Random(17), runs = 2, known = ahead)

        // then: two runs as they were before anything known counted
        runs(KnownAhead.None).map { it.toList() } shouldBe listOf(
            listOf(1336.295522200908, 1552.509857173156, 1404.5792408737475, 1439.5487698396535),
            listOf(1009.9422266344587, 1244.4154697116774, 1484.9736613306547, 1808.9312658917047),
        )
        // and 300 known to go out this month moves each run by 300 at each step, its draws as they were
        val out = known(0 to KnownStep(cash = -300.0, income = 0.0, card = 0.0))
        runs(out).zip(runs(KnownAhead.None)).forEach { (moved, plain) ->
            moved.indices.forEach { moved[it] shouldBe (plain[it] - 300.0 plusOrMinus 1e-9) }
        }
    }

    // What's known of the [steps], set against 6 past months alike: what each brought in and its cards
    // charged after the point this month is at, [rest], and in all of it, [month].
    private fun known(
        vararg steps: Pair<Int, KnownStep>,
        rest: InAndCharged = None,
        month: InAndCharged = None,
    ) = KnownAhead(steps.toMap(), List(6) { rest }, List(6) { month })

    // How the month after this one moves, the same in every run: from 1,000 now, with 6 past months
    // that moved nothing after the point this month is at and [change] in all, and what's known [ahead].
    private fun nextMonth(change: Double, ahead: KnownAhead): Double =
        simulateCloses(1_000.0, List(6) { 0.0 }, List(6) { change }, months = 2, Random(14), known = ahead)
            .map { it[1] - it[0] }.distinct().single()

    private fun days(from: LocalDate, count: Int): List<LocalDate> = (0 until count).map { from.plusDays(it.toLong()) }

    private companion object {
        const val Trials = 400
        const val Payday = 27
        const val Today = 9

        val None = InAndCharged(income = 0.0, card = 0.0)
    }
}
