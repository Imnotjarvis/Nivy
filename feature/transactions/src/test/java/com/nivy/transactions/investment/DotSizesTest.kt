package com.nivy.transactions.investment

import androidx.compose.ui.unit.dp
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.Test

/** How large the dots of an investment's updates are, by how far apart they come. */
class DotSizesTest {

    @Test
    fun `dots 8 dp apart or more are whole`() {
        sizes(0, 8, 40) shouldBe listOf(3.dp, 3.dp, 3.dp)
        sizes(120) shouldBe listOf(3.dp)
        dotSizes(emptyList()).shouldBeEmpty()
    }

    @Test
    fun `those of a crowd are alike, as the nearest two in it need`() {
        // 7 and 5 dp apart, then 20: the last isn't in it.
        sizes(0, 7, 12, 32) shouldBe listOf(2.5.dp, 2.5.dp, 2.5.dp, 3.dp)
        // Two crowds, each with its own.
        sizes(0, 6, 40, 47, 49) shouldBe listOf(2.5.dp, 2.5.dp, 0.dp, 0.dp, 0.dp)
    }

    @Test
    fun `those that would run into one another aren't drawn`() {
        dotSizes(listOf(0.dp, 4.5.dp)) shouldBe listOf(2.5.dp, 2.5.dp)
        dotSizes(listOf(0.dp, 4.4.dp)) shouldBe listOf(0.dp, 0.dp)
        // Two at one time too.
        sizes(10, 10, 60) shouldBe listOf(0.dp, 0.dp, 3.dp)
    }

    private fun sizes(vararg across: Int) = dotSizes(across.map { it.dp })
}
