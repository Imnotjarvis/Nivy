package com.nivy.wallet.domain.pure.simulator

import com.nivy.wallet.utils.HalfCent
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.YearMonth
import kotlin.random.Random

/**
 * How much a repeating cost, or the price of something bought with a loan, can be before too many
 * runs go under a floor: each run's room worked out exactly, as a bisection on the value finds it,
 * and a one-off's as before.
 */
class RoomTest {
    @Test
    fun `a repeating cost's room is the least each month's end leaves for each time it came out`() {
        // given four runs, and 100 a month from February, their second month, over a floor of 800
        val cost = WhatIf.Repeating(amount = 100.0, months = 1, from = February)

        // when
        val under = underFloor(cost, ThreeMonths, FourRuns, floor = 800.0).shouldNotBeNull()

        // then A leaves 900 + 100 - 800 = 200 in February and (1,200 + 200 - 800) / 2 = 300 in March;
        // B 400 then 275, C 500 then 325, D 450 then 175
        FourRuns.map { eachTimeRoom(it, intArrayOf(0, 1, 2), amount = 100.0, floor = 800.0) } shouldBe
            listOf(200.0, 275.0, 325.0, 175.0)
        under.count(100.0) shouldBe 0
        // D ends March at 800 exactly at 175: not under
        under.count(175.0) shouldBe 0
        under.count(175.5) shouldBe 1
        under.count(200.0) shouldBe 1
        under.count(200.5) shouldBe 2
        under.count(275.5) shouldBe 3
        under.count(325.0) shouldBe 3
        under.count(325.5) shouldBe 4
        under.largest(share = 0.25) shouldBe 200.0
        under.largest(share = 0.0) shouldBe 175.0
    }

    @Test
    fun `a run under the floor before the cost first comes out is under whatever it costs`() {
        // given a floor of 950: B ends January at 900, before the cost comes out
        val cost = WhatIf.Repeating(amount = 100.0, months = 1, from = February)

        // when
        val under = underFloor(cost, ThreeMonths, FourRuns, floor = 950.0).shouldNotBeNull()

        // then B is under at an amount of nothing; A has room for 50, D for 100 and C for 250
        under.count(0.0) shouldBe 1
        under.count(50.0) shouldBe 1
        under.count(50.5) shouldBe 2
        under.count(100.5) shouldBe 3
        under.count(250.5) shouldBe 4
        under.largest(share = 0.0).shouldBeNull()
        under.largest(share = 0.25) shouldBe 50.0
    }

    @Test
    fun `a loan's room is the largest price whose payment the month's ends leave room for`() {
        // given a phone bought in January, 1,000 down with 50 of costs, then 10 payments of 100 at 0%
        // from February: the four runs over a floor of 1,000, B ending January at 900
        val phone = WhatIf.Financed(
            financing = Financing(price = 2_000.0, downPayment = 1_000.0, payments = 10, rate = 0.0, startCosts = 50.0),
            start = January,
        )

        // when
        val under = underFloor(phone, ThreeMonths, FourRuns, floor = 1_000.0).shouldNotBeNull()

        // then each payment can be what the month's ends leave for each, as a repeating cost's: A none
        // (900 + 100 - 1,000 in February), D 75 ((950 + 200 - 1,000) / 2), C 225; and ten of them the
        // price over the down payment. B is under even at the down payment's price.
        under.least shouldBe 1_000.0
        under.count(1_000.0) shouldBe 1
        under.count(1_001.0) shouldBe 2
        under.count(1_750.0) shouldBe 2
        under.count(1_750.1) shouldBe 3
        under.count(3_250.0) shouldBe 3
        under.count(3_250.1) shouldBe 4
        under.largest(share = 0.0).shouldBeNull()
        under.largest(share = 0.5) shouldBe 1_750.0
    }

    @Test
    fun `a repeating cost's rooms are those a bisection on its amount finds`() {
        // given two years of runs, and 75 every 3 months from the third month to the twentieth
        val cost = WhatIf.Repeating(amount = 75.0, months = 3, from = TwoYears[2], until = TwoYears[19])
        val times = timesBy(cost, TwoYears).shouldNotBeNull()

        // when
        val found = RandomRuns.map { ends -> bisected(ends, cost, least = 0.0) { cost.copy(amount = it) } }

        // then a run under even at nothing has less room than nothing
        found.count { it == Double.NEGATIVE_INFINITY } shouldBeInRange Mixed
        RandomRuns.forEachIndexed { run, ends ->
            val room = eachTimeRoom(ends, times, cost.amount, Floor)
            if (found[run] == Double.NEGATIVE_INFINITY) {
                room shouldBeLessThan 0.0
            } else {
                room shouldBe (found[run] plusOrMinus Close)
            }
        }
    }

    @Test
    fun `a loan's rooms are the prices a bisection on its price finds, to the rounding of its payments`() {
        // given two years of runs, and a car bought in the fourth month: 1,000 down and 150 of costs,
        // then 12 payments at 6.9% with 2 for each, and 1,500 a month after the last
        val car = WhatIf.Financed(
            financing = Financing(
                price = 6_000.0,
                downPayment = 1_000.0,
                payments = 12,
                rate = 0.069,
                startCosts = 150.0,
                paymentCost = 2.0,
                finalPayment = 1_500.0,
            ),
            start = TwoYears[3],
        )
        val times = timesBy(car, TwoYears).shouldNotBeNull()

        // when
        val found = RandomRuns.map { ends ->
            bisected(ends, car, least = car.financing.downPayment) { price ->
                car.copy(financing = car.financing.copy(price = price))
            }
        }

        // then
        found.count { it == Double.NEGATIVE_INFINITY } shouldBeInRange Mixed
        RandomRuns.forEachIndexed { run, ends ->
            val room = loanRoom(ends, times, car.financing, Floor)
            if (found[run] == Double.NEGATIVE_INFINITY) {
                room shouldBe Double.NEGATIVE_INFINITY
            } else {
                room shouldBe (found[run] plusOrMinus HalfCent * car.financing.payments)
            }
        }
    }

    @Test
    fun `a one-off's figures are worked out as before`() {
        // given a laptop in the sixth month: a run has room for what its lowest month from then on leaves, the
        // laptop's price put back, or none when it's under the floor before
        val laptop = WhatIf.Once(1_400.0, TwoYears[5])
        val rooms = RandomRuns.map { ends ->
            if (ends.take(5).min() < Floor) Double.NEGATIVE_INFINITY else ends.drop(5).min() + 1_400.0 - Floor
        }
        val before = UnderFloor(rooms.toDoubleArray())

        // when
        val under = underFloor(laptop, TwoYears, RandomRuns, Floor).shouldNotBeNull()

        // then
        val prices = (0..60).map { it * 100.0 }
        prices.map { under.count(it) } shouldBe prices.map { before.count(it) }
        under.underPast(share = 1.0) shouldBe before.underPast(share = 1.0)
        under.largest(share = 0.1) shouldBe before.largest(share = 0.1)
        under.least shouldBe 0.0
    }

    @Test
    fun `money in, or a value that moves no month's end, has no room`() {
        underFloor(WhatIf.Repeating(100.0, 1, from = February, income = true), ThreeMonths, FourRuns, 800.0)
            .shouldBeNull()
        underFloor(WhatIf.Once(100.0, February, income = true), ThreeMonths, FourRuns, 800.0).shouldBeNull()
        underFloor(WhatIf.Once(100.0, March.plusMonths(1)), ThreeMonths, FourRuns, 800.0).shouldBeNull()
        underFloor(WhatIf.Repeating(100.0, 12, from = March.plusMonths(1)), ThreeMonths, FourRuns, 800.0)
            .shouldBeNull()
        // Bought in March, the loan's first payment falls in April
        underFloor(WhatIf.Financed(Phone, start = March), ThreeMonths, FourRuns, 800.0).shouldBeNull()
    }

    @Test
    fun `a loan's value comes out with each payment, not with the down payment or the final one`() {
        // given two payments from February, then a final payment in April
        val loan = WhatIf.Financed(Phone.copy(payments = 2, finalPayment = 100.0), start = January)
        val months = (0L until 5L).map { January.plusMonths(it) }

        // then
        timesBy(loan, months) shouldBe intArrayOf(0, 1, 2, 2, 2)
        timesBy(WhatIf.Repeating(100.0, 2, from = February), months) shouldBe intArrayOf(0, 1, 1, 2, 2)
        timesBy(WhatIf.Once(100.0, March), months) shouldBe intArrayOf(0, 0, 1, 1, 1)
    }

    @Test
    fun `the value past which a share of the runs go under`() {
        // given rooms of 175, 200, 275 and 325
        val under = UnderFloor(doubleArrayOf(325.0, 175.0, 275.0, 200.0))

        // then
        under.underPast(share = 1.0) shouldBe 325.0
        under.underPast(share = 0.99) shouldBe 325.0
        under.underPast(share = 0.75) shouldBe 275.0
        under.underPast(share = 0.5) shouldBe 200.0
        // A loan's price isn't under its down payment
        UnderFloor(doubleArrayOf(Double.NEGATIVE_INFINITY, 4_000.0, 5_200.0), least = 4_900.0)
            .underPast(share = 0.5) shouldBe 4_900.0
    }

    @Test
    fun `a loan's largest price isn't under its down payment`() {
        // given 4,930 rounded down to 4,900, under a down payment of 4,925
        UnderFloor(doubleArrayOf(4_930.0, 6_000.0), least = 4_925.0).largest(share = 0.0) shouldBe 4_925.0
        UnderFloor(doubleArrayOf(31_383.24, 40_000.0), least = 4_900.0).largest(share = 0.0) shouldBe 31_000.0
        UnderFloor(doubleArrayOf(Double.NEGATIVE_INFINITY, 6_000.0), least = 4_900.0).largest(share = 0.0)
            .shouldBeNull()
    }

    private companion object {
        val January: YearMonth = YearMonth.of(2027, 1)
        val February: YearMonth = YearMonth.of(2027, 2)
        val March: YearMonth = YearMonth.of(2027, 3)
        val ThreeMonths = listOf(January, February, March)

        // Four runs of three month ends.
        val FourRuns = listOf(
            doubleArrayOf(1_200.0, 900.0, 1_200.0),
            doubleArrayOf(900.0, 1_100.0, 1_150.0),
            doubleArrayOf(1_100.0, 1_200.0, 1_250.0),
            doubleArrayOf(1_200.0, 1_150.0, 950.0),
        )

        // 1,000 down on a 2,000 phone, then 10 payments of 100 at 0%.
        val Phone = Financing(price = 2_000.0, downPayment = 1_000.0, payments = 10, rate = 0.0)

        val TwoYears = (0L until 24L).map { January.plusMonths(it) }
        const val Floor = 2_000.0

        // 300 runs of two years from 2,300, each month moving by -350 to 450: some under the floor at
        // once, some later, some never.
        val RandomRuns: List<DoubleArray> = Random(12).let { random ->
            List(300) {
                var end = 2_300.0
                DoubleArray(TwoYears.size) {
                    end += random.nextDouble(-350.0, 450.0)
                    end
                }
            }
        }

        // Of the 300 runs, how many may be under before the value first comes out: some, not all.
        val Mixed = 30..270

        const val Close = 1e-6
        const val Halvings = 100
        const val Ceiling = 1e9

        /**
         * The largest value at which [ends], each month's end with [own] in it, stay at the floor or
         * over at every month's end with [at] that value instead, by bisection from [least]; less
         * than anything when they don't even at [least].
         */
        fun bisected(ends: DoubleArray, own: WhatIf, least: Double, at: (Double) -> WhatIf): Double {
            fun stays(value: Double): Boolean {
                val tried = at(value)
                var back = 0.0
                return TwoYears.indices.all { month ->
                    back += own.spentIn(TwoYears[month]) - tried.spentIn(TwoYears[month])
                    ends[month] + back >= Floor
                }
            }
            if (!stays(least)) return Double.NEGATIVE_INFINITY
            var low = least
            var high = least + 1.0
            while (stays(high) && high < Ceiling) {
                low = high
                high *= 2
            }
            repeat(Halvings) {
                val middle = (low + high) / 2
                if (stays(middle)) low = middle else high = middle
            }
            return low
        }
    }
}
