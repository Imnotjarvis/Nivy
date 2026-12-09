package com.nivy.wallet.domain.pure.forecast

import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test
import kotlin.random.Random

class SpreadTest {
    @Test
    fun `a step's ends are its runs' values there, lowest first`() {
        val runs = listOf(doubleArrayOf(3.0, 30.0), doubleArrayOf(1.0, 10.0), doubleArrayOf(2.0, 20.0))

        endsAt(runs, 1).toList() shouldBe listOf(10.0, 20.0, 30.0)
    }

    @Test
    fun `a curve's area over its line is 1`() {
        // given 2,000 ends, normal around 15,000 with a few far out
        val random = Random(1)
        val ends = DoubleArray(2_000) { 15_000.0 + 400.0 * random.nextGaussian() + if (it % 97 == 0) 900.0 else 0.0 }
            .sortedArray()

        // when
        val line = amountLine(listOf(ends)).shouldNotBeNull()
        val curve = curve(ends, line).shouldNotBeNull()

        // then, by trapezoids between its points
        curve.heights.size shouldBe SpreadPoints
        val gap = (line.hi - line.lo) / (SpreadPoints - 1)
        val area = (1 until SpreadPoints).sumOf { (curve.heights[it - 1] + curve.heights[it]) / 2 * gap }
        area shouldBe (1.0 plusOrMinus 0.03)
    }

    @Test
    fun `of two steps, the narrower peaks higher`() {
        // given a step spread 100 wide and one spread 400 wide, drawn the same way
        val random = Random(2)
        val near = DoubleArray(2_000) { 10_000.0 + 100.0 * random.nextGaussian() }.sortedArray()
        val far = DoubleArray(2_000) { 10_000.0 + 400.0 * random.nextGaussian() }.sortedArray()

        // when both are drawn along the line they share
        val line = amountLine(listOf(near, far)).shouldNotBeNull()

        // then
        curve(near, line).shouldNotBeNull().heights.max() shouldBeGreaterThan
            curve(far, line).shouldNotBeNull().heights.max()
    }

    @Test
    fun `the line runs from the 0,3rd to the 99,7th percentile, 4 in 100 more each side`() {
        // given 1,001 ends from 0 to 1,000: the 0.3rd is 3, the 99.7th 997
        val ends = DoubleArray(1_001) { it.toDouble() }

        val line = amountLine(listOf(ends)).shouldNotBeNull()

        // then 994 wide, 39.76 more on each side
        line.lo shouldBe (3.0 - 39.76 plusOrMinus 1e-9)
        line.hi shouldBe (997.0 + 39.76 plusOrMinus 1e-9)
        line.amount(0) shouldBe line.lo
        line.amount(SpreadPoints - 1) shouldBe (line.hi plusOrMinus 1e-9)
    }

    @Test
    fun `below counts the ends under an amount, exactly`() {
        // given ends with repeats, as runs that replay the same months have
        val random = Random(3)
        val ends = DoubleArray(2_000) { (random.nextInt(400) * 5).toDouble() }.sortedArray()

        // then at amounts between ends, at an end's exact value, and past either side
        val amounts = listOf(-1.0, 0.0, 2.5, 500.0, 1_000.0, 1_234.5, ends[700], ends.last(), 5_000.0)
        amounts.forEach { amount -> below(ends, amount) shouldBe ends.count { it < amount } }
    }

    @Test
    fun `runs that all end alike have no spread`() {
        val ends = DoubleArray(2_000) { 12_000.0 }

        amountLine(listOf(ends)).shouldBeNull()
        curve(ends, AmountLine(11_000.0, 13_000.0)).shouldBeNull()
    }

    private fun Random.nextGaussian(): Double =
        kotlin.math.sqrt(-2.0 * kotlin.math.ln(1.0 - nextDouble())) * kotlin.math.cos(2.0 * Math.PI * nextDouble())
}
