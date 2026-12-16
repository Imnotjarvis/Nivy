package com.nivy.wallet.ui.component

import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * A budget's bar: within its limit, the share of the track that was spent, full at the limit itself;
 * over it, all of the bar, with the limit's share of what was spent where its gap falls. A refund
 * fills none of the track, and a limit of nothing is gone past by anything spent.
 */
class BudgetBarShapeTest {
    @Test
    fun `nothing spent fills none of the track`() {
        // given
        val spent = 0.0

        // when
        val shape = budgetBarShape(spent = spent, limit = 300.0)

        // then
        shape shouldBe BudgetBarShape(over = false, share = 0.0)
    }

    @Test
    fun `half the limit spent fills half the track`() {
        // given
        val spent = 150.0

        // when
        val shape = budgetBarShape(spent = spent, limit = 300.0)

        // then
        shape shouldBe BudgetBarShape(over = false, share = 0.5)
    }

    @Test
    fun `exactly the limit spent fills the whole track, without going over`() {
        // given
        val spent = 450.0

        // when
        val shape = budgetBarShape(spent = spent, limit = 450.0)

        // then
        shape shouldBe BudgetBarShape(over = false, share = 1.0)
    }

    @Test
    fun `a little over, the limit falls close to the bar's end`() {
        // given: 40 cents over 50.00
        val spent = 50.40

        // when
        val shape = budgetBarShape(spent = spent, limit = 50.0)

        // then: 50.00 of 50.40
        shape.over shouldBe true
        shape.share shouldBe (0.9921 plusOrMinus Tiny)
    }

    @Test
    fun `a lot over, the limit falls an eighth of the way along`() {
        // given: eight times the limit
        val spent = 400.0

        // when
        val shape = budgetBarShape(spent = spent, limit = 50.0)

        // then
        shape shouldBe BudgetBarShape(over = true, share = 0.125)
    }

    @Test
    fun `far over, the limit keeps its share of what was spent`() {
        // given: over twelve times a limit of a million
        val spent = 12_345_678.90

        // when
        val shape = budgetBarShape(spent = spent, limit = 1_000_000.0)

        // then: 1,000,000.00 of 12,345,678.90
        shape.over shouldBe true
        shape.share shouldBe (0.0810 plusOrMinus Tiny)
    }

    @Test
    fun `anything spent is over a limit of nothing, which falls at the bar's start`() {
        // given
        val limit = 0.0

        // when
        val shape = budgetBarShape(spent = 20.0, limit = limit)

        // then
        shape shouldBe BudgetBarShape(over = true, share = 0.0)
    }

    @Test
    fun `nothing spent of a limit of nothing is an empty track, not over`() {
        // given
        val limit = 0.0

        // when
        val shape = budgetBarShape(spent = 0.0, limit = limit)

        // then
        shape shouldBe BudgetBarShape(over = false, share = 0.0)
    }

    @Test
    fun `less than nothing spent, as refunds can leave, fills none of the track`() {
        // given: 25.00 more refunded than spent
        val spent = -25.0

        // when
        val shape = budgetBarShape(spent = spent, limit = 300.0)

        // then
        shape shouldBe BudgetBarShape(over = false, share = 0.0)
    }

    private companion object {
        // A ten-thousandth of the bar's length: well under a pixel on any phone.
        const val Tiny = 0.0001
    }
}
