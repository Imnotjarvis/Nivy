package com.nivy.wallet.ui.component

import io.kotest.matchers.shouldBe
import org.junit.Test

/** Which part of a total its panel says took the most. */
class LargestAloneTest {

    @Test
    fun `the largest, wherever it is`() {
        largestAlone(listOf(520.0, 380.0, 230.0), "EUR") shouldBe 0
        largestAlone(listOf(120.0, 380.0, 230.0), "EUR") shouldBe 1
    }

    @Test
    fun `none where another is as large`() {
        largestAlone(listOf(380.0, 380.0, 230.0), "EUR") shouldBe null
        // As large to the cent, which is all their rows show: 30.30 either way.
        largestAlone(listOf(10.10 + 20.20, 30.30), "EUR") shouldBe null
        largestAlone(listOf(30.30, 30.31), "EUR") shouldBe 1
    }

    @Test
    fun `two as large as each other don't hide a larger one`() {
        largestAlone(listOf(520.0, 380.0, 380.0), "EUR") shouldBe 0
    }

    @Test
    fun `none where there's only one, or none at all`() {
        largestAlone(listOf(520.0), "EUR") shouldBe null
        largestAlone(emptyList(), "EUR") shouldBe null
    }
}
