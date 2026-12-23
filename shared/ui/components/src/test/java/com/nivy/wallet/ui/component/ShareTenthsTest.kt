package com.nivy.wallet.ui.component

import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt

/** The parts' shares of a total as their rows write them: tenths of a percent that come to 100.0%. */
class ShareTenthsTest {

    @Test
    fun `three parts of the same amount come to 100,0 percent`() {
        // Each rounded on its own would be 33.3%, and the three 99.9%.
        shareTenths(listOf(100.0, 100.0, 100.0), total = 300.0) shouldBe listOf(334, 333, 333)
    }

    @Test
    fun `everyday amounts come to 100,0 percent, each within a tenth of its share`() {
        // Each rounded on its own: 38.6%, 28.0%, 17.0%, 9.4%, 5.1% and 1.8%, 99.9% in all.
        val amounts = listOf(486.20, 352.75, 214.30, 118.45, 64.10, 22.95)
        val total = amounts.sum()

        val tenths = shareTenths(amounts, total)

        tenths.sum() shouldBe 1_000
        amounts.forEachIndexed { index, amount ->
            abs(tenths[index] - (amount / total * 1_000).roundToInt()) shouldBeLessThan 2
        }
    }

    @Test
    fun `parts that don't make the total keep what they come to`() {
        // A quarter and a half of the total: 75.0% between them, not stretched to 100.0%.
        shareTenths(listOf(25.0, 50.0), total = 100.0) shouldBe listOf(250, 500)
    }

    @Test
    fun `nothing in total, nothing to share`() {
        shareTenths(listOf(0.0, 0.0), total = 0.0) shouldBe listOf(0, 0)
    }
}
