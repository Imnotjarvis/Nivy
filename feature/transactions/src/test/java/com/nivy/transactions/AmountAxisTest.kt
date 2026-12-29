package com.nivy.transactions

import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldHaveAtMostSize
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.doubles.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The lines of an [AmountAxis]: the round amounts they're at, and the amounts' names. */
class AmountAxisTest {

    @Test
    fun `the lines are at round amounts, from under the least to over the most`() {
        roundAmounts(least = 5_200.0, most = 7_640.0, parts = 4) shouldBe listOf(5_000.0, 6_000.0, 7_000.0, 8_000.0)
        roundAmounts(least = 1_000.0, most = 1_090.0, parts = 4) shouldBe
            listOf(1_000.0, 1_025.0, 1_050.0, 1_075.0, 1_100.0)
        roundAmounts(least = -120.0, most = 310.0, parts = 4) shouldBe listOf(-200.0, 0.0, 200.0, 400.0)
    }

    @Test
    fun `with room for fewer lines, they're further apart`() {
        roundAmounts(least = 5_200.0, most = 7_640.0, parts = 3) shouldBe listOf(5_000.0, 6_000.0, 7_000.0, 8_000.0)
        roundAmounts(least = 5_200.0, most = 7_640.0, parts = 2) shouldBe listOf(4_000.0, 6_000.0, 8_000.0)
    }

    @Test
    fun `an amount just past the last line doesn't add one`() {
        roundAmounts(least = 5_000.0, most = 8_050.0, parts = 4) shouldBe listOf(5_000.0, 6_000.0, 7_000.0, 8_000.0)
        roundAmounts(least = 5_000.0, most = 8_200.0, parts = 4) shouldBe
            listOf(5_000.0, 6_000.0, 7_000.0, 8_000.0, 9_000.0)
    }

    @Test
    fun `one amount alone is measured from 0`() {
        roundAmounts(least = 1_000.0, most = 1_000.0, parts = 4) shouldBe listOf(0.0, 250.0, 500.0, 750.0, 1_000.0)
        roundAmounts(least = -50.0, most = -50.0, parts = 2) shouldBe listOf(-50.0, -25.0, 0.0)
        roundAmounts(least = 0.0, most = 0.0, parts = 4) shouldBe listOf(0.0)
    }

    @Test
    fun `two amounts that only differ by what a sum is off by are one`() {
        val sum = 100.10 + 100.10 + 100.10
        (sum == 300.30) shouldBe false
        roundAmounts(least = minOf(sum, 300.30), most = maxOf(sum, 300.30), parts = 4) shouldBe
            listOf(0.0, 100.0, 200.0, 300.0)
        roundAmounts(least = 0.0, most = 0.1 + 0.2 - 0.3, parts = 4) shouldBe listOf(0.0)
    }

    @Test
    fun `whatever the amounts, they're within the lines, and those are no more than asked for`() {
        val amounts = listOf(-2_000_000.0, -999.99, -5.0, -0.01, 0.0, 0.00000003, 0.1, 0.3, 7.0, 99.9, 12_345.67, 3e9)
        for (least in amounts) {
            for (most in amounts.filter { it > least }) {
                for (parts in 2..4) {
                    withClue("$least to $most in $parts") {
                        val lines = roundAmounts(least, most, parts)
                        val part = lines[1] - lines[0]
                        lines shouldHaveAtMostSize parts + 1
                        lines.first() shouldBeLessThanOrEqual least + part * 0.001
                        lines.last() shouldBeGreaterThanOrEqual most - part * 0.101
                    }
                }
            }
        }
    }

    @Test
    fun `whole amounts are named without decimals, others all with the same`() {
        amountNames(listOf(-200.0, 0.0, 200.0)) shouldBe listOf("-200", "0", "200")
        amountNames(listOf(5_000.0, 7_500.0)) shouldBe listOf("5,000", "7,500")
        amountNames(listOf(0.0, 2.5, 5.0)) shouldBe listOf("0.00", "2.50", "5.00")
        amountNames(listOf(0.0, 0.0025, 0.005)) shouldBe listOf("0.0000", "0.0025", "0.0050")
    }

    @Test
    fun `from 100k on they're all shortened, unless that would round one`() {
        amountNames(listOf(95_000.0, 97_500.0, 100_000.0)) shouldBe listOf("95k", "97.50k", "100k")
        amountNames(listOf(0.0, 1_000_000.0, 2_000_000.0)) shouldBe listOf("0", "1m", "2m")
        amountNames(listOf(1_000_000.0, 1_002_500.0, 1_005_000.0)) shouldBe
            listOf("1,000,000", "1,002,500", "1,005,000")
        amountNames(listOf(1_000_000.0, 1_025_000.0, 1_050_000.0)) shouldBe
            listOf("1,000,000", "1,025,000", "1,050,000")
        amountNames(listOf(100_000.0, 100_025.0, 100_050.0)) shouldBe listOf("100,000", "100,025", "100,050")
    }
}
