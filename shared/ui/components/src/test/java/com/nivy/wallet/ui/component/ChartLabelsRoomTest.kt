package com.nivy.wallet.ui.component

import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * What's written around a chart keeps its room: under it, a label between the ends, as a "Today",
 * is left out where it would meet one of them; over it, the legend goes under the panel's title
 * where the two would meet. Edges and widths in pixels.
 */
class ChartLabelsRoomTest {
    @Test
    fun `a label between the ends is left out where it would meet one of them`() {
        // given the first date, today and the last date, today 2 px from the last
        val spans = listOf(0..80, 510..590, 592..680)

        // then
        leftOut(index = 1, spans = spans, optional = setOf(1), gap = 8) shouldBe true
    }

    @Test
    fun `it's left out as well when it only comes nearer than the gap`() {
        // given today 6 px after the first date
        val spans = listOf(0..80, 86..166, 592..680)

        // then
        leftOut(index = 1, spans = spans, optional = setOf(1), gap = 8) shouldBe true
    }

    @Test
    fun `a label clear of both ends stays`() {
        // given
        val spans = listOf(0..80, 300..380, 592..680)

        // then
        leftOut(index = 1, spans = spans, optional = setOf(1), gap = 8) shouldBe false
    }

    @Test
    fun `the ends stay, whatever comes near them`() {
        // given today over the first date
        val spans = listOf(0..80, 60..140, 592..680)

        // then
        leftOut(index = 0, spans = spans, optional = setOf(1), gap = 8) shouldBe false
        leftOut(index = 2, spans = spans, optional = setOf(1), gap = 8) shouldBe false
    }

    @Test
    fun `a legend is beside its panel's title while both have room, and under it otherwise`() {
        // then
        legendBeside(title = 300, legend = 250, gap = 24, width = 600) shouldBe true
        legendBeside(title = 320, legend = 270, gap = 24, width = 600) shouldBe false
    }

    @Test
    fun `without a legend the title has the row to itself`() {
        // then
        legendBeside(title = 590, legend = 0, gap = 24, width = 600) shouldBe true
    }
}
