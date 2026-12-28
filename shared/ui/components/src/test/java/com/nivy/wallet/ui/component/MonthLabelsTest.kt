package com.nivy.wallet.ui.component

import io.kotest.matchers.shouldBe
import org.junit.Test

/** The labels under a chart, in pixels: 694 across, on a phone 411 dp wide at 2 pixels a dp. */
class MonthLabelsTest {
    @Test
    fun `a year's names all have room`() {
        // 43 each, 58 from one's start to the next one's
        withRoom(places = TwelveMonths, widths = List(12) { 43 }, width = 694, gap = 4) shouldBe (0..11).toList()
    }

    @Test
    fun `in large text every other name has room, or every third, the last month's among them`() {
        // 57 each, so not a pixel between them
        withRoom(places = TwelveMonths, widths = List(12) { 57 }, width = 694, gap = 5) shouldBe
            listOf(1, 3, 5, 7, 9, 11)
        // 87 each, on a narrow phone, whose slots are 49: the last one's, kept inside, would meet the last but two's
        withRoom(places = TwelveMonths, widths = List(12) { 87 }, width = 592, gap = 8) shouldBe
            listOf(2, 5, 8, 11)
    }

    @Test
    fun `the first month's label gives way to a January near it`() {
        // June 2024, and January 2025, 2026 and 2027, of 33 months: June's ends at 116, January's starts at 100
        val places = listOf(0.5f, 7.5f, 19.5f, 31.5f).map { it / 33 }

        withRoom(places, widths = List(4) { 116 }, width = 694, gap = 16) shouldBe listOf(1, 2, 3)
    }

    @Test
    fun `over many years the Januaries with room are as many years apart`() {
        fun shown(years: Int) = withRoom(
            // From a December on, up to the January of the three months ahead.
            places = List(years + 1) { (1.5f + it * 12) / (years * 12 + 3) },
            widths = List(years + 1) { 116 },
            width = 694,
            gap = 16,
        )

        // 5 years, 132 pixels each: the first's and the last's, kept inside, would meet the ones beside them
        shown(years = 5) shouldBe listOf(1, 3, 5)
        // 20 years, 34 each
        shown(years = 20) shouldBe listOf(2, 8, 14, 20)
    }

    @Test
    fun `a month picked keeps its label as others are left out`() {
        // Two years' initials in large text, 19 each on a slot of 18, March of the first year picked, then January
        fun shown(picked: Int) = withRoom(
            places = List(24) { (it + 0.5f) / 24 },
            widths = List(24) { 19 },
            width = 432,
            gap = 5,
            kept = picked,
        )

        shown(picked = 3) shouldBe (1..23 step 2).toList()
        shown(picked = 0) shouldBe (0..22 step 2).toList()
    }

    @Test
    fun `a label has room as near as the gap, and no nearer`() {
        // from 5 to 45, and from 55 to 95
        fun shown(gap: Int) = withRoom(places = listOf(0.25f, 0.75f), widths = listOf(40, 40), width = 100, gap = gap)

        shown(gap = 10) shouldBe listOf(0, 1)
        shown(gap = 11) shouldBe listOf(1)
    }

    @Test
    fun `a label kept inside the chart is as near as it's drawn`() {
        // from 10 to 50, and from 60 to 100, where centered it would start at 78
        fun shown(gap: Int) = withRoom(places = listOf(0.3f, 0.98f), widths = listOf(40, 40), width = 100, gap = gap)

        shown(gap = 10) shouldBe listOf(0, 1)
        shown(gap = 11) shouldBe listOf(1)
    }

    @Test
    fun `with room for one label alone, it's the last`() {
        withRoom(places = listOf(0.25f, 0.75f), widths = listOf(120, 120), width = 100, gap = 4) shouldBe listOf(1)
        withRoom(places = emptyList(), widths = emptyList(), width = 100, gap = 4) shouldBe emptyList()
    }

    private companion object {
        val TwelveMonths = List(12) { (it + 0.5f) / 12 }
    }
}
