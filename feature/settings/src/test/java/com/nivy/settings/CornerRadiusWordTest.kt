package com.nivy.settings

import com.nivy.ui.R
import io.kotest.matchers.shouldBe
import org.junit.Test

class CornerRadiusWordTest {
    @Test
    fun `no radius is square`() {
        // when
        val word = cornerRadiusWord(0)

        // then
        word shouldBe R.string.corner_radius_square
    }

    @Test
    fun `from 1 dp to 8 dp, the corners are slight`() {
        // when
        val words = (1..8).map { cornerRadiusWord(it) }.toSet()

        // then
        words shouldBe setOf(R.string.corner_radius_slight)
    }

    @Test
    fun `past 8 dp, they're round`() {
        // when
        val words = listOf(9, 16, 48).map { cornerRadiusWord(it) }.toSet()

        // then
        words shouldBe setOf(R.string.corner_radius_round)
    }
}
