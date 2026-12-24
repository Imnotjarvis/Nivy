package com.nivy.design.system.shapes

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.Test
import kotlin.math.abs

/** The app's corner curve, on a corner of radius 100, and the shape that draws it. */
class SmoothCornersTest {
    @Test
    fun `a square corner is its tip`() {
        smoothCorner(radius = 0f, room = 500f) shouldBe listOf(Offset.Zero)
    }

    @Test
    fun `with no room past its radius, a corner is a quarter circle`() {
        val corner = smoothCorner(radius = 100f, room = 100f)

        corner.first() shouldBe Offset(100f, 0f)
        corner.last() shouldBe Offset(0f, 100f)
        corner.drawn().maxOf { it.fromQuarterCircle() } shouldBeLessThan 0.01f
    }

    @Test
    fun `with room, it leaves its sides 1_53 times its radius from the corner`() {
        val corner = smoothCorner(radius = 100f, room = 500f)

        corner.first().x shouldBe (152.87f plusOrMinus 0.01f)
        corner.first().y shouldBe 0f
    }

    @Test
    fun `it keeps within 1_4 percent of its radius of a quarter circle`() {
        val furthest = smoothCorner(radius = 100f, room = 500f).drawn().maxOf { it.fromQuarterCircle() }

        furthest shouldBe (1.38f plusOrMinus 0.02f)
    }

    @Test
    fun `with some room, it takes all of it and no more`() {
        smoothCorner(radius = 100f, room = 120f).first().x shouldBe (120f plusOrMinus 0.01f)
    }

    @Test
    fun `it comes in as it goes out`() {
        val corner = smoothCorner(radius = 100f, room = 130f)

        corner.reversed().map { Offset(it.y, it.x) } shouldBe corner
    }

    @Test
    fun `a pill's ends are half circles, drawn as a rounded rectangle`() {
        val outline = corners(40).createOutline(Size(160f, 48f), LayoutDirection.Ltr, Density(1f))

        (outline as Outline.Rounded).roundRect.topLeftCornerRadius.x shouldBe 24f
    }

    @Test
    fun `shapes of the same corners are equal, so what they draw is kept`() {
        corners(16) shouldBe corners(16)
        corners(16).hashCode() shouldBe corners(16).hashCode()
        corners(16) shouldNotBe corners(17)
        corners(16) shouldNotBe corners(16).copy(bottomEnd = CornerSize(0.dp))
    }

    private fun corners(radius: Int) = CornerSize(radius.dp).let { SmoothCornerShape(it, it, it, it) }
}

// Points along the corner's three curves.
private fun List<Offset>.drawn(): List<Offset> = (0 until size - 1 step 3).flatMap { curve ->
    val (from, to, end) = subList(curve + 1, curve + 4)
    (0..100).map { step ->
        val t = step / 100f
        val left = 1 - t
        this[curve] * (left * left * left) + from * (3 * left * left * t) + to * (3 * left * t * t) + end * (t * t * t)
    }
}

// How far a point is from the outline a quarter circle of radius 100 rounds.
private fun Offset.fromQuarterCircle(): Float = when {
    x > 100f -> y
    y > 100f -> x
    else -> abs((this - Offset(100f, 100f)).getDistance() - 100f)
}
