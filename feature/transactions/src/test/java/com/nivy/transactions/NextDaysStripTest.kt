package com.nivy.transactions

import com.nivy.wallet.ui.component.heldPoint
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Where a finger holds a day on the next days' strip, on a 411 dp phone and on one 360 dp wide. */
class NextDaysStripTest {

    @Test
    fun `a finger holds the cell it's on, the end cells to their outer edges`() {
        // given: the strip as wide as a panel's text, 3.5 px a dp, its cells 2 dp apart
        listOf(347f, 296f).map { it * Density }.forEach { width ->
            val gap = 2 * Density
            val cell = (width - gap * (NextDaysCount - 1)) / NextDaysCount
            val reach = stripReach(width, gap)

            // when a finger is at x, as the strip's touch, [reach] past each end, has it
            fun held(x: Float) = heldPoint(x + reach, width + 2 * reach, NextDaysCount + 2, 1..NextDaysCount) - 1

            // then
            (0 until NextDaysCount).forEach { day ->
                val left = day * (cell + gap)
                listOf(left, left + cell / 2, left + cell).forEach { x -> held(x) shouldBe day }
            }
            held(-reach.toFloat()) shouldBe 0
            held(width + reach) shouldBe NextDaysCount - 1
        }
    }

    private companion object {
        const val Density = 3.5f
    }
}
