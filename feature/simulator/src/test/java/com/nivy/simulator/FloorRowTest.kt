package com.nivy.simulator

import io.kotest.matchers.shouldBe
import org.junit.Test

/** Where the floor's amount goes in the panel "How much it can cost": beside its name, or under it. */
class FloorRowTest {
    @Test
    fun `the amount sits beside the name when the name fits on one line beside it, else under`() {
        // given a row 300 px wide, the amount and the name 42 px apart

        // then a name 130 px wide fits beside an amount of 128 px, and one 131 px wide doesn't
        floorBeside(title = 130, pill = 128, gap = 42, width = 300) shouldBe true
        floorBeside(title = 131, pill = 128, gap = 42, width = 300) shouldBe false
    }
}
