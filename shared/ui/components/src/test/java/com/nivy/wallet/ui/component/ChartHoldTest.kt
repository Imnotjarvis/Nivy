package com.nivy.wallet.ui.component

import io.kotest.matchers.shouldBe
import org.junit.Test

class ChartHoldTest {

    @Test
    fun `a finger holds the nearest point`() {
        // 30 points across 290 px: one every 10 px.
        heldPoint(x = 41f, width = 290f, points = 30, allowed = 0..29) shouldBe 4
        heldPoint(x = 46f, width = 290f, points = 30, allowed = 0..29) shouldBe 5
        heldPoint(x = 145f, width = 290f, points = 30, allowed = 0..29) shouldBe 15
    }

    @Test
    fun `past either edge, the edge's point`() {
        heldPoint(x = -30f, width = 290f, points = 30, allowed = 0..29) shouldBe 0
        heldPoint(x = 0f, width = 290f, points = 30, allowed = 0..29) shouldBe 0
        heldPoint(x = 290f, width = 290f, points = 30, allowed = 0..29) shouldBe 29
        heldPoint(x = 400f, width = 290f, points = 30, allowed = 0..29) shouldBe 29
    }

    @Test
    fun `a point outside those allowed gives the nearest allowed`() {
        // A month's 30 days after its start, 0 to 30, today the 15th: from the 1st to the 15th.
        heldPoint(x = 0f, width = 300f, points = 31, allowed = 1..15) shouldBe 1
        heldPoint(x = 90f, width = 300f, points = 31, allowed = 1..15) shouldBe 9
        heldPoint(x = 250f, width = 300f, points = 31, allowed = 1..15) shouldBe 15
    }

    @Test
    fun `a chart with no width or one point holds the first allowed`() {
        heldPoint(x = 10f, width = 0f, points = 30, allowed = 0..29) shouldBe 0
        heldPoint(x = 10f, width = 100f, points = 1, allowed = 0..0) shouldBe 0
    }

    @Test
    fun `of points not evenly apart, a finger holds the nearest, past either end too`() {
        val places = listOf(0f, 0.1f, 0.6f, 1f)

        heldPlace(at = 0.04f, places) shouldBe 0
        heldPlace(at = 0.34f, places) shouldBe 1
        heldPlace(at = 0.36f, places) shouldBe 2
        heldPlace(at = -0.2f, places) shouldBe 0
        heldPlace(at = 1.3f, places) shouldBe 3
        heldPlace(at = 0.5f, places = emptyList()) shouldBe null
        // of two at one place, the later
        heldPlace(at = 0.5f, listOf(0f, 0.6f, 0.6f, 1f)) shouldBe 2
    }
}
