package com.nivy.balance.detail

import com.nivy.balance.BalanceSample
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.LocalDate

/** Which point Spent each day marks, on the sample: November 2026 seen on the 9th. */
class MarkedPointTest {
    private val detail = checkNotNull(BalanceSample.State.detail)

    @Test
    fun `the day picked, or today's without one`() {
        detail.markedPoint(LocalDate.of(2026, 11, 5)) shouldBe 4
        detail.markedPoint(picked = null) shouldBe 8
    }

    @Test
    fun `a day ahead, or of another month, isn't one to pick`() {
        detail.markedPoint(LocalDate.of(2026, 11, 10)) shouldBe 8
        detail.markedPoint(LocalDate.of(2026, 10, 5)) shouldBe 8
    }

    @Test
    fun `over, a month marks the day the most was spent on`() {
        val october = BalanceSample.FinishedOctober
        val rent = october.points.indexOf(LocalDate.of(2026, 10, 25))
        october.markedPoint(picked = null) shouldBe rent
        october.markedPoint(LocalDate.of(2026, 10, 2)) shouldBe 1
    }

    @Test
    fun `a month without spending marks none`() {
        val october = BalanceSample.FinishedOctober
        val nothing = october.copy(spentByPoint = october.points.map { 0.0 }.toImmutableList())
        nothing.markedPoint(picked = null) shouldBe null
    }
}
