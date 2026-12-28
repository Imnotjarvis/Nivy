package com.nivy.widget.look

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.kotest.assertions.withClue
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.floats.shouldBeGreaterThanOrEqual
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.Test
import kotlin.math.hypot
import kotlin.math.sqrt

class WidgetCornersTest {
    @Test
    fun `a widget's corners are the app's radius, and its blocks' that less the 8 dp they're in by`() {
        // when
        val corners = WidgetCorners(28.dp, Wide)

        // then
        corners.outer shouldBe 28.dp
        corners.inset shouldBe 8.dp
        corners.block shouldBe 20.dp
        corners.insideOutline shouldBe 18.dp
    }

    @Test
    fun `at 16 dp the corners are those the drawables bring before Android 12`() {
        // when
        val corners = WidgetCorners(16.dp, Wide)

        // then
        corners.outer shouldBe 16.dp
        corners.block shouldBe 8.dp
        corners.insideOutline shouldBe 6.dp
    }

    @Test
    fun `with square corners the blocks still have 4 dp, as in the app, and what's in an outline 2`() {
        // when
        val corners = WidgetCorners(0.dp, Wide)

        // then
        corners.outer shouldBe 0.dp
        corners.inset shouldBe 8.dp
        corners.block shouldBe 4.dp
        corners.insideOutline shouldBe 2.dp
    }

    @Test
    fun `the corners are never more than half the widget's shorter side`() {
        WidgetCorners(48.dp, DpSize(172.dp, 60.dp)).outer shouldBe 30.dp
        WidgetCorners(48.dp, DpSize(50.dp, 220.dp)).outer shouldBe 25.dp
        WidgetCorners(48.dp, DpSize(172.dp, 102.dp)).outer shouldBe 48.dp
    }

    @Test
    fun `in rounder corners a button is as far from their curve as from the edges`() {
        listOf(32, 40, 48, 60).forEach { radius ->
            withClue("$radius dp") {
                // given
                val corners = WidgetCorners(radius.dp, DpSize(360.dp, 220.dp))
                val inset = corners.inset.value

                // when: from the middle of the widget's corner to the far side of the button's round end
                val middles = (radius - inset - ButtonEnd) * sqrt(2f)
                val gap = radius - middles - ButtonEnd

                // then
                gap shouldBe (8f plusOrMinus 0.01f)
                inset shouldBeGreaterThanOrEqual 8f
            }
        }
    }

    @Test
    fun `the text on the page lines up with the text in its blocks, closer in under 240 dp wide`() {
        WidgetCorners(28.dp, DpSize(240.dp, 220.dp)).run {
            textInBlock shouldBe 12.dp
            textInset shouldBe 20.dp
        }
        WidgetCorners(28.dp, DpSize(239.dp, 220.dp)).run {
            textInBlock shouldBe 8.dp
            textInset shouldBe 16.dp
        }
    }

    @Test
    fun `the curve is the corner's quarter circle, as far in as it's high`() {
        // given
        val corners = WidgetCorners(40.dp, Wide)

        // then
        corners.curveAt(0.dp) shouldBe 40.dp
        corners.curveAt((-4).dp) shouldBe 40.dp
        corners.curveAt(40.dp) shouldBe 0.dp
        corners.curveAt(100.dp) shouldBe 0.dp
        (1..39).forEach { y ->
            withClue("$y dp") {
                val curve = corners.curveAt(y.dp).value
                hypot(40f - curve, 40f - y) shouldBe (40f plusOrMinus 0.01f)
            }
        }
    }

    @Test
    fun `a line of text is never under the corners' curve`() {
        // given: half circles for ends
        val corners = WidgetCorners(110.dp, DpSize(360.dp, 220.dp))
        fun Dp.isUnder(curve: Dp) = value < curve.value

        // then
        listOf(4, 8, 12, 24, 60, 110).forEach { y ->
            withClue("$y dp") {
                corners.textInsetAt(y.dp).isUnder(corners.curveAt(y.dp)) shouldBe false
            }
        }
        corners.textInsetAt(110.dp) shouldBe corners.textInset
        corners.textInset.value shouldBeLessThan corners.textInsetAt(12.dp).value
        WidgetCorners(28.dp, Wide).run { textInsetAt(12.dp) shouldBe textInset }
    }

    private companion object {
        val Wide = DpSize(360.dp, 220.dp)

        // Half as tall as a button 48 dp tall.
        const val ButtonEnd = 24f
    }
}
