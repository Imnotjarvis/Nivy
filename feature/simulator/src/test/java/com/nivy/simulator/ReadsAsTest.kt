package com.nivy.simulator

import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.formatAlways
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random

/** Two amounts read the same when they're written the same, and are told apart also while they're hidden. */
class ReadsAsTest {
    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
    }

    @Test
    fun `two amounts read the same just when they're written the same`() {
        // given amounts a few tenths of a cent apart, around zero and far from it, and a half of a cent that a
        // Double holds exactly
        val random = Random(9)
        val near = List(400) { random.nextDouble(-0.03, 0.03) }
        val far = List(100) { random.nextDouble(-90_000.0, 90_000.0) }.flatMap { amount ->
            listOf(amount, amount + random.nextDouble(-0.01, 0.01), -amount)
        }
        val halves = listOf(0.125, 0.375, -0.125, -0.375, 0.12, 0.13, 0.38, -0.12, 1_250.625, 1_250.62, 1_250.63)
        val amounts = near + far + halves + listOf(0.0, -0.0, 0.0049, -0.0049, 0.0051, -0.0051)

        // then
        amounts.forEach { one ->
            amounts.filter { abs(it - one) < 1 || it == -one }.forEach { other -> sameAsWritten(one, other, "EUR") }
        }
    }

    @Test
    fun `an amount of crypto is told apart to its ninth decimal`() {
        // given
        val random = Random(9)
        val near = List(300) { random.nextDouble(-0.000_000_003, 0.000_000_003) }
        val amounts = near + near.map { 0.35 + it } + listOf(0.0, 0.35, 0.350_000_001, 0.350_000_000_4, -0.35)

        // then
        amounts.forEach { one -> amounts.forEach { other -> sameAsWritten(one, other, "BTC") } }
        0.35.readsAs(0.350_000_001, "BTC") shouldBe false
        0.35.readsAs(0.350_000_001, "EUR") shouldBe true
    }

    @Test
    fun `half a cent goes to the even one, as a phone writes it`() {
        // A phone's number format rounds the digits an amount reads as, 1.015, and not the little less that a
        // Double holds, as the computer's these tests run on does.
        1.015.readsAs(1.02, "EUR") shouldBe true
        1.015.readsAs(1.01, "EUR") shouldBe false
        1.025.readsAs(1.02, "EUR") shouldBe true
        (-1.015).readsAs(-1.02, "EUR") shouldBe true
    }

    @Test
    fun `an amount past any number reads as itself alone`() {
        Double.POSITIVE_INFINITY.readsAs(Double.POSITIVE_INFINITY, "EUR") shouldBe true
        Double.POSITIVE_INFINITY.readsAs(Double.NEGATIVE_INFINITY, "EUR") shouldBe false
        Double.POSITIVE_INFINITY.readsAs(100.0, "EUR") shouldBe false
        Double.NaN.readsAs(100.0, "EUR") shouldBe false
    }

    @Test
    fun `amounts are told apart while they're hidden`() {
        // when
        AmountPrivacy.hidden = true

        // then
        100.0.readsAs(200.0, "EUR") shouldBe false
        100.0.readsAs(-100.0, "EUR") shouldBe false
        100.0.readsAs(100.004, "EUR") shouldBe true
    }

    private fun sameAsWritten(one: Double, other: Double, currency: String) {
        withClue("$one and $other $currency") {
            one.readsAs(other, currency) shouldBe (one.formatAlways(currency) == other.formatAlways(currency))
        }
    }
}
