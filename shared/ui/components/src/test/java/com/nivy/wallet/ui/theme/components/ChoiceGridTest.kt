package com.nivy.wallet.ui.theme.components

import io.kotest.matchers.shouldBe
import org.junit.Test

/** How many of a grid's choices go on a line, as a repeat's days, weeks, months and years do. */
class ChoiceGridTest {
    @Test
    fun `every choice is on one line while each is whole there`() {
        choicesInRow(count = 4, most = 4) { true } shouldBe 4
    }

    // Three a line would leave the last alone under them.
    @Test
    fun `where one would be cut, the lines have as many as fill each of them`() {
        choicesInRow(count = 4, most = 4) { it <= 3 } shouldBe 2
        choicesInRow(count = 3, most = 3) { it <= 2 } shouldBe 1
    }

    @Test
    fun `choices that need the whole width go under each other`() {
        choicesInRow(count = 4, most = 4) { false } shouldBe 1
    }
}
