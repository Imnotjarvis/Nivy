package com.nivy.wallet.ui.component

import io.kotest.assertions.withClue
import io.kotest.matchers.floats.plusOrMinus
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
    }

    @Test
    fun `points a finger tells apart are found where they are`() {
        fingerPlaces(listOf(0.1f, 0.2f, 0.7f), least = 0.1f) shouldBeAbout listOf(0.1f, 0.2f, 0.7f)
        // The first and the last just inside the chart, with their room.
        fingerPlaces(listOf(0f, 0.5f, 1f), least = 0.1f) shouldBeAbout listOf(0.05f, 0.5f, 0.95f)
        fingerPlaces(emptyList(), least = 0.1f) shouldBe emptyList()
    }

    @Test
    fun `those nearer to each other are given room around where they are, and the rest stay`() {
        fingerPlaces(listOf(0.2f, 0.5f, 0.5f, 0.52f, 0.9f), least = 0.1f) shouldBeAbout
            listOf(0.2f, 0.406f, 0.506f, 0.606f, 0.9f)
        // Pushed into the next one, that one gives way too.
        fingerPlaces(listOf(0.5f, 0.5f, 0.58f), least = 0.1f) shouldBeAbout listOf(0.426f, 0.526f, 0.626f)
        // At an end, all to the one side there is.
        fingerPlaces(listOf(0.1f, 0.98f, 0.99f, 1f), least = 0.1f) shouldBeAbout listOf(0.1f, 0.75f, 0.85f, 0.95f)
    }

    @Test
    fun `where not all have that room, each has an even share, in order`() {
        fingerPlaces(List(4) { 1f }, least = 0.5f) shouldBeAbout listOf(0.125f, 0.375f, 0.625f, 0.875f)

        // Two hundred of them, crowded at the end: each is held somewhere, one after the other.
        val touched = fingerPlaces(List(200) { 0.9f + it * 0.0005f }, least = 0.03f)
        (0 until 200).map { heldPlace(at = (it + 0.5f) / 200, touched) } shouldBe List(200) { it }
    }

    private infix fun List<Float>.shouldBeAbout(others: List<Float>) {
        withClue(this) {
            size shouldBe others.size
            zip(others) { one, other -> one shouldBe (other plusOrMinus 0.001f) }
        }
    }
}
