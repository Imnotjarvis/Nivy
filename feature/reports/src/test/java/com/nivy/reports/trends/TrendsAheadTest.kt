package com.nivy.reports.trends

import com.nivy.wallet.domain.pure.forecast.AmountLine
import com.nivy.wallet.domain.pure.forecast.SpreadPoints
import io.kotest.matchers.shouldBe
import org.junit.Test
import kotlin.math.abs

class TrendsAheadTest {
    @Test
    fun `the target starts at the nearest month's middle, to a twentieth of its power of ten`() {
        defaultTarget(14_703.0) shouldBe 14_500.0
        defaultTarget(14_760.0) shouldBe 15_000.0
        defaultTarget(2_380.0) shouldBe 2_400.0
        defaultTarget(-14_703.0) shouldBe -14_500.0
    }

    @Test
    fun `a dragged target snaps to a hundredth of the power of ten, inside the line`() {
        // given the face view's line from 14,201 to 17,333, the nearest month's middle at 14,703
        val line = AmountLine(14_201.0, 17_333.0)

        snappedTarget(15_049.0, 14_703.0, line) shouldBe 15_000.0
        snappedTarget(15_051.0, 14_703.0, line) shouldBe 15_100.0
        // past either end, the round amount just inside it
        snappedTarget(13_000.0, 14_703.0, line) shouldBe 14_300.0
        snappedTarget(19_000.0, 14_703.0, line) shouldBe 17_300.0
    }

    @Test
    fun `outcomes of 100 are the share below, rounded`() {
        outOf100(below = 29, runs = 2_000) shouldBe 1
        outOf100(below = 170, runs = 2_000) shouldBe 9
        outOf100(below = 0, runs = 2_000) shouldBe 0
        outOf100(below = 2_000, runs = 2_000) shouldBe 100
    }

    @Test
    fun `the ridges' axis has round amounts across their line`() {
        amountTicks(AmountLine(13_905.9, 17_345.1), 4) shouldBe listOf(14_000.0, 15_000.0, 16_000.0, 17_000.0)
        amountTicks(AmountLine(5.0, 5.0), 4) shouldBe emptyList()
    }

    @Test
    fun `a tap on a ridge's body picks that month`() {
        Ridges.indices.forEach { month ->
            val x = Layout.x(Centers[month], month)
            Layout.pick(x, Layout.base(month) - 4f) shouldBe month
        }
    }

    @Test
    fun `where two ridges overlap, the front one is picked`() {
        // given a point inside the nearest ridge and the one behind it
        val x = Layout.x(42.0, 0)
        val y = Layout.base(0) - 35f
        Layout.inBody(0, x, y) shouldBe true
        Layout.inBody(1, x, y) shouldBe true

        Layout.pick(x, y) shouldBe 0
    }

    @Test
    fun `a tap on a month's name picks that month`() {
        Ridges.indices.forEach { month ->
            Layout.pick(Layout.nameRoom / 2 + month * Layout.stepX, Layout.base(month) - 6f) shouldBe month
        }
    }

    @Test
    fun `above everything is the furthest month, below everything the nearest`() {
        Layout.pick(300f, 2f) shouldBe 2
        Layout.pick(300f, -40f) shouldBe 2
        Layout.pick(300f, Layout.height) shouldBe 0
        Layout.pick(10f, Layout.height + 40f) shouldBe 0
    }

    private companion object {
        val Line = AmountLine(0.0, 100.0)
        val Centers = listOf(30.0, 50.0, 70.0)

        // A bump a month, a triangle 25 wide on each side of its center.
        val Ridges = Centers.map { center ->
            DoubleArray(SpreadPoints) { (1 - abs(Line.amount(it) - center) / 25).coerceAtLeast(0.0) }
        }

        val Layout = RidgeLayout(
            width = 400f,
            height = 176f,
            nameRoom = 36f,
            stepX = 24f,
            stepY = 28f,
            tall = 84f,
            floorInset = 1f,
            line = Line,
            curves = Ridges,
        )
    }
}
