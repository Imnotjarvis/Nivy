package com.nivy.wallet.domain.pure.simulator

import com.nivy.wallet.domain.pure.forecast.ForecastRuns
import com.nivy.wallet.domain.pure.forecast.bandsByStep
import com.nivy.wallet.domain.pure.forecast.simulateMonths
import com.nivy.wallet.domain.pure.spending.median
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.YearMonth
import kotlin.random.Random

/**
 * The savings ahead with a simulation, their likely range, and their lowest; and how much a one-off
 * expense can cost before too many runs go under a floor.
 */
class SavingsTest {
    @Test
    fun `months as steady as the past add up exactly, with and without the simulation`() {
        // given three months: the first saves 100, the second spends 500 more than comes in
        val months = listOf(month(1, change = 100.0), month(2, change = -500.0), month(3, change = 100.0))

        // when
        val savings = savingsAhead(start = 1_000.0, months = months, past = Steady, random = Random(1))
            .shouldNotBeNull()

        // then
        savings.with.map { it.likely } shouldBe listOf(1_100.0, 600.0, 700.0)
        savings.with.map { it.low } shouldBe listOf(1_100.0, 600.0, 700.0)
        savings.without shouldBe listOf(1_100.0, 1_200.0, 1_300.0)
        savings.lowest shouldBe LowestSavings(YearMonth.of(2027, 2), likely = 600.0, low = 600.0)
        savings.backBy.shouldBeNull()
    }

    @Test
    fun `back by the first month after the lowest that's back to the start`() {
        // given
        val months = listOf(
            month(1, change = -500.0),
            month(2, change = 300.0, before = 300.0),
            month(3, change = 300.0, before = 300.0),
        )

        // when
        val savings = savingsAhead(start = 1_000.0, months = months, past = Steady, random = Random(2))
            .shouldNotBeNull()

        // then
        savings.lowest.month shouldBe YearMonth.of(2027, 1)
        savings.backBy shouldBe YearMonth.of(2027, 3)
    }

    @Test
    fun `a past that varied spreads the savings ahead, and a busier run goes lower`() {
        // given months that each save 200, and a past whose everyday spending went from 500 to 1,100
        val months = (1..12).map { month(it, change = 200.0) }
        val varied = (1..12).map { PastMonth(YearMonth.of(2026, it), income = 2_000.0, everyday = 450.0 + 50.0 * it) }

        // when
        val savings = savingsAhead(start = 1_000.0, months = months, past = varied, random = Random(3))
            .shouldNotBeNull()

        // then each month's band holds its likely value, the last spread widest
        savings.with.forEach { band ->
            band.low shouldBeLessThan band.likely
            band.likely shouldBeLessThan band.high
        }
        val first = savings.with.first()
        val last = savings.with.last()
        (first.high - first.low) shouldBeLessThan (last.high - last.low)
        savings.lowest.low shouldBeLessThan savings.lowest.likely
    }

    @Test
    fun `the first car's savings are lowest in March 2027, likely where its months add up to`() {
        // given the sample year with the first car
        val usual = usualMonths(SimulatorSample.Past, SimulatorSample.YearMonths, SimulatorSample.Planned, false)
        val months = simulate(usual.shouldNotBeNull(), SimulatorSample.FirstCar)

        // when
        val savings = savingsAhead(SimulatorSample.Savings, months, SimulatorSample.Past, Random(7)).shouldNotBeNull()

        // then: 500 more each month, 8,609.55 after December, 4,353.55 after March's down payment
        savings.lowest.month shouldBe YearMonth.of(2027, 3)
        savings.lowest.likely shouldBe (4_353.55 plusOrMinus Likely)
        savings.lowest.low shouldBeLessThan savings.lowest.likely
        savings.with.first().likely shouldBe (8_609.55 plusOrMinus Likely)
        savings.without.last() shouldBe (14_109.55 plusOrMinus 0.01)
    }

    @Test
    fun `the same seed runs the same`() {
        val months = (1..6).map { month(it, change = 100.0 * it - 300.0) }
        val varied = (1..12).map { PastMonth(YearMonth.of(2026, it), income = 2_000.0, everyday = 400.0 + 37.0 * it) }

        savingsAhead(1_000.0, months, varied, Random(4)) shouldBe savingsAhead(1_000.0, months, varied, Random(4))
    }

    @Test
    fun `no months, no savings ahead`() {
        savingsAhead(start = 1_000.0, months = emptyList(), past = Steady, random = Random(5)).shouldBeNull()
    }

    @Test
    fun `the savings ahead follow each month's change`() {
        // given a month saving 300 and one spending 300 more than comes in, without a simulation
        val months = listOf(month(1, change = 300.0, before = 300.0), month(2, change = -300.0, before = -300.0))

        // when
        val savings = savingsAhead(start = 0.0, months = months, past = Steady, random = Random(6)).shouldNotBeNull()

        // then
        savings.with.last().likely shouldBe (0.0 plusOrMinus 1e-9)
        savings.without.last() shouldBe (0.0 plusOrMinus 1e-9)
    }

    @Test
    fun `keeping the runs leaves the savings as they were`() {
        // given
        val months = (1..12).map { month(it, change = 150.0 * (it % 4) - 200.0) }

        // when
        val with = savingsAhead(1_000.0, months, Varied, Random(8), keepRuns = true).shouldNotBeNull()
        val without = savingsAhead(1_000.0, months, Varied, Random(8)).shouldNotBeNull()

        // then the bands to the last digit, and the runs only when asked for
        with.copy(runs = null) shouldBe without
        with.runs.shouldNotBeNull()
        without.runs.shouldBeNull()
    }

    @Test
    fun `the runs kept are those the bands come from, and a one-off's lows are theirs`() {
        // given
        val months = (1..6).map { month(it, change = 100.0 * it - 300.0) }

        // when
        val savings = savingsAhead(1_000.0, months, Varied, Random(9), keepRuns = true).shouldNotBeNull()

        // then the same as the runs drawn again with the same seed, and each run's lowest before the
        // third month and from it on a pass over them
        val usual = median(Varied.map { it.everyday }) ?: 0.0
        val apart = Varied.flatMap { listOf(usual - it.everyday, it.everyday - usual) }
        val expected = months.runningFold(1_000.0) { savings, month -> savings + month.change }.drop(1)
        val runs = simulateMonths(0.0, apart, months.size, Random(9))
            .map { noise -> DoubleArray(months.size) { expected[it] + noise[it] } }
        val kept = savings.runs.shouldNotBeNull()
        kept shouldBe SavingsRuns(runs)
        kept.ends.size shouldBe ForecastRuns
        bandsByStep(kept.ends) shouldBe savings.with
        runLows(kept.ends, month = 3) shouldBe RunLows(
            before = runs.map { run -> run.take(3).min() }.toDoubleArray(),
            after = runs.map { run -> run.drop(3).min() }.toDoubleArray(),
        )
    }

    @Test
    fun `without a past to vary them, the one run kept is the months as they add up`() {
        // given
        val months = listOf(month(1, change = 100.0), month(2, change = -500.0))

        // when
        val savings = savingsAhead(1_000.0, months, past = emptyList(), random = Random(10), keepRuns = true)

        // then
        savings?.runs shouldBe SavingsRuns(listOf(doubleArrayOf(1_100.0, 600.0)))
    }

    @Test
    fun `each run's lowest before the one-off's month, and from it on`() {
        runLows(FourRuns, month = 1) shouldBe RunLows(
            before = doubleArrayOf(1_200.0, 900.0, 1_100.0, 1_200.0),
            after = doubleArrayOf(900.0, 1_100.0, 1_200.0, 950.0),
        )
        runLows(FourRuns, month = 0).before.toList() shouldBe List(4) { Double.POSITIVE_INFINITY }
    }

    @Test
    fun `a run goes under once the price takes more than the room it leaves`() {
        // given rooms of 100, 300, 400 and 150 over a floor of 800, the expense paid nothing now
        val under = UnderFloor(runLows(FourRuns, month = 1), floor = 800.0, paid = 0.0)

        // then
        under.runs shouldBe 4
        under.count(0.0) shouldBe 0
        // A at 800 exactly: not under
        under.count(100.0) shouldBe 0
        under.count(150.0) shouldBe 1
        under.count(151.0) shouldBe 2
        under.count(400.0) shouldBe 3
        under.count(401.0) shouldBe 4
        under.underPast(share = 1.0) shouldBe 400.0
    }

    @Test
    fun `a run under the floor before the expense's month is under whatever it costs`() {
        // given a floor of 950: B was at 900 the month before, A at 900 with the expense paid
        val lows = runLows(FourRuns, month = 1)

        // then B is under at a price of nothing, A too as long as the expense isn't added back
        UnderFloor(lows, floor = 950.0, paid = 0.0).count(0.0) shouldBe 2
        UnderFloor(lows, floor = 950.0, paid = 100.0).count(0.0) shouldBe 1
        UnderFloor(lows, floor = 950.0, paid = 100.0).count(50.0) shouldBe 1
        UnderFloor(lows, floor = 950.0, paid = 100.0).count(51.0) shouldBe 2
    }

    @Test
    fun `a run already under the floor without the expense is under at a price of nothing`() {
        val lows = RunLows(before = doubleArrayOf(1_000.0, 1_000.0), after = doubleArrayOf(700.0, 900.0))

        UnderFloor(lows, floor = 800.0, paid = 0.0).count(0.0) shouldBe 1
        // Every run is under whatever it costs: past nothing.
        UnderFloor(lows, floor = 1_100.0, paid = 0.0).underPast(share = 1.0) shouldBe 0.0
    }

    @Test
    fun `runs that leave the same room go under together`() {
        val lows = RunLows(
            before = doubleArrayOf(1_000.0, 1_000.0, 1_000.0),
            after = doubleArrayOf(900.0, 900.0, 950.0),
        )
        val under = UnderFloor(lows, floor = 800.0, paid = 0.0)

        under.count(100.0) shouldBe 0
        under.count(100.5) shouldBe 2
        under.count(150.0) shouldBe 2
        under.count(150.5) shouldBe 3
    }

    @Test
    fun `the largest price within a share of the runs`() {
        // given rooms of 100, 150, 300 and 400
        val under = UnderFloor(runLows(FourRuns, month = 1), floor = 800.0, paid = 0.0)

        // then 1 run of 4 may go under up to 150, none up to 100
        under.largest(share = 0.25) shouldBe 150.0
        under.count(150.0) shouldBe 1
        under.largest(share = 0.0) shouldBe 100.0
    }

    @Test
    fun `a price of nothing can be the largest, and none fits when nothing does`() {
        // given rooms of none for B, -50 for A, 0 for D and 250 for C
        val under = UnderFloor(runLows(FourRuns, month = 1), floor = 950.0, paid = 0.0)

        // then
        under.largest(share = 0.5) shouldBe 0.0
        under.largest(share = 0.25).shouldBeNull()
    }

    @Test
    fun `the largest price comes down to half a tenth of its power of ten`() {
        val lows = RunLows(before = doubleArrayOf(10_000.0), after = doubleArrayOf(8_472.0))

        UnderFloor(lows, floor = 0.0, paid = 0.0).largest(share = 0.0) shouldBe 8_450.0
        roundDownPrice(8_472.0) shouldBe 8_450.0
        roundDownPrice(472.0) shouldBe 470.0
        roundDownPrice(8_450.0) shouldBe 8_450.0
        roundDownPrice(1_000.0) shouldBe 1_000.0
        roundDownPrice(0.0) shouldBe 0.0
    }

    private companion object {
        // How far the likely savings may sit from where the months add up to: the runs' middle.
        const val Likely = 100.0

        // A year of everyday spending of 700 every month.
        val Steady = (1..12).map { PastMonth(YearMonth.of(2026, it), income = 2_000.0, everyday = 700.0) }

        // A year whose everyday spending went from 400 to 844, oldest first.
        val Varied = (1..12).map { PastMonth(YearMonth.of(2026, it), income = 2_000.0, everyday = 400.0 + 37.0 * it) }

        // Four runs of three month ends.
        val FourRuns = listOf(
            doubleArrayOf(1_200.0, 900.0, 1_200.0),
            doubleArrayOf(900.0, 1_100.0, 1_150.0),
            doubleArrayOf(1_100.0, 1_200.0, 1_250.0),
            doubleArrayOf(1_200.0, 1_150.0, 950.0),
        )

        // A month of 2027 that saves [before] without the simulation, and [change] with it.
        fun month(number: Int, change: Double, before: Double = 100.0): SimulatedMonth {
            val usual = UsualMonth(
                month = YearMonth.of(2027, number),
                income = 2_000.0,
                plannedIncome = 0.0,
                planned = 0.0,
                everyday = 2_000.0 - before,
            )
            return SimulatedMonth(usual, spent = before - change, received = 0.0)
        }
    }
}
