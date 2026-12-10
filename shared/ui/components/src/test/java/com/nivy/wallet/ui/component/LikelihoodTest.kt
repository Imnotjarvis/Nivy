package com.nivy.wallet.ui.component

import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * How likely a count of a simulation's runs is, as the forecasts write it: a whole percent, never
 * 0% or 100%, as a simulation can promise neither. Of 2,000 runs, as the forecasts make.
 */
class LikelihoodTest {
    @Test
    fun `none of the runs is under 1 percent, and so is a count that rounds to none`() {
        likelihood(count = 0, total = 2_000) shouldBe "under 1%"
        likelihood(count = 1, total = 2_000) shouldBe "under 1%"
        likelihood(count = 9, total = 2_000) shouldBe "under 1%"
    }

    @Test
    fun `from half a percent, it rounds to 1 percent`() {
        // 0.5%, 0.95% and 1%
        likelihood(count = 10, total = 2_000) shouldBe "1%"
        likelihood(count = 19, total = 2_000) shouldBe "1%"
        likelihood(count = 20, total = 2_000) shouldBe "1%"
    }

    @Test
    fun `all of the runs is over 99 percent, and so is a count that rounds to all`() {
        // 99.5% and 100%
        likelihood(count = 1_990, total = 2_000) shouldBe "over 99%"
        likelihood(count = 2_000, total = 2_000) shouldBe "over 99%"
        // 99.45%
        likelihood(count = 1_989, total = 2_000) shouldBe "99%"
    }

    @Test
    fun `in between, it's the whole percent, a half rounded up`() {
        // 1.45%, 8.5% and 13%
        likelihood(count = 29, total = 2_000) shouldBe "1%"
        likelihood(count = 170, total = 2_000) shouldBe "9%"
        likelihood(count = 260, total = 2_000) shouldBe "13%"
    }

    @Test
    fun `to start a sentence, it's capitalized`() {
        likelihood(count = 0, total = 2_000, capitalized = true) shouldBe "Under 1%"
        likelihood(count = 2_000, total = 2_000, capitalized = true) shouldBe "Over 99%"
        likelihood(count = 260, total = 2_000, capitalized = true) shouldBe "13%"
    }

    @Test
    fun `nothing of no runs at all is under 1 percent`() {
        likelihood(count = 0, total = 0) shouldBe "under 1%"
    }
}
