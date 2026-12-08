package com.nivy.wallet.ui.component

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * Where a chart's values are written: by their points, inside the chart and clear of the band over
 * its dates, off its lines and apart from each other. Edges and sizes in pixels, labels 60 by 20.
 */
class ChartLabelsTest {
    // A chart 400 wide, its dates 8 under its bottom; the band takes the last 8 px of the chart.
    private val room = LabelRoom(Rect(0f, 0f, 400f, 220f), datesTop = 216f, datesBand = 8f, gap = 4f)

    private fun label(x: Float, y: Float, above: Boolean = true, optional: Boolean = false) =
        ChartLabel(Offset(x, y), 60f, 20f, above, gapAbove = 8f, gapBelow = 10f, optional = optional)

    @Test
    fun `a label goes over its point, centered on it`() {
        // when
        val placed = placeLabels(listOf(label(200f, 100f)), emptyList(), room)

        // then
        placed shouldBe listOf(PlacedLabel(Rect(170f, 72f, 230f, 92f), patch = false))
    }

    @Test
    fun `a label that prefers it goes under its point`() {
        // when
        val placed = placeLabels(listOf(label(200f, 100f, above = false)), emptyList(), room)

        // then
        placed.single()?.box shouldBe Rect(170f, 110f, 230f, 130f)
    }

    @Test
    fun `a label by the chart's edge is kept inside its width`() {
        // when
        val placed = placeLabels(listOf(label(390f, 100f)), emptyList(), room)

        // then
        placed.single()?.box?.left shouldBe 340f
    }

    @Test
    fun `a label that would enter the band over the dates goes over its point`() {
        // given a point 18 px over the band: under it, the label would end 22 px lower
        val placed = placeLabels(listOf(label(200f, 190f, above = false)), emptyList(), room)

        // then
        placed.single()?.box shouldBe Rect(170f, 162f, 230f, 182f)
    }

    @Test
    fun `a label with room on neither side is clamped inside the chart`() {
        // given a chart 40 high
        val low = room.copy(plot = Rect(0f, 0f, 400f, 40f), datesTop = 56f)

        // when
        val placed = placeLabels(listOf(label(200f, 20f)), emptyList(), low)

        // then
        placed.single()?.box?.top shouldBe 0f
    }

    @Test
    fun `a label a line crosses goes to the other side`() {
        // given a line coming down into the point through the label over it
        val line = listOf(Offset(150f, 60f), Offset(200f, 100f))

        // when
        val placed = placeLabels(listOf(label(200f, 100f)), listOf(line), room)

        // then
        placed shouldBe listOf(PlacedLabel(Rect(170f, 110f, 230f, 130f), patch = false))
    }

    @Test
    fun `a line 3 px from a label crosses it`() {
        // given a line across, 3 px under the label over the point
        val line = listOf(Offset(0f, 95f), Offset(400f, 95f))

        // when
        val placed = placeLabels(listOf(label(200f, 100f)), listOf(line), room)

        // then
        placed.single()?.box?.top shouldBe 110f
    }

    @Test
    fun `a label lines cross on both sides stays on its own, on a patch`() {
        // given lines across over and under the point
        val lines = listOf(listOf(Offset(0f, 80f), Offset(400f, 80f)), listOf(Offset(0f, 120f), Offset(400f, 120f)))

        // when
        val placed = placeLabels(listOf(label(200f, 100f)), lines, room)

        // then
        placed shouldBe listOf(PlacedLabel(Rect(170f, 72f, 230f, 92f), patch = true))
    }

    @Test
    fun `of two labels nearer than the gap, the later goes to its other side`() {
        // when
        val placed = placeLabels(listOf(label(200f, 100f), label(210f, 98f)), emptyList(), room)

        // then
        placed.map { it?.box?.top } shouldBe listOf(72f, 108f)
    }

    @Test
    fun `the later label moves just enough away when its other side has no room`() {
        // given a row 30 high, as the values over bars
        val row = room.copy(plot = Rect(0f, 0f, 400f, 30f))
        val labels = listOf(ChartLabel(Offset(100f, 20f), 40f, 20f), ChartLabel(Offset(130f, 20f), 40f, 20f))

        // when
        val placed = placeLabels(labels, emptyList(), row)

        // then
        placed.map { it?.box?.left } shouldBe listOf(80f, 124f)
    }

    @Test
    fun `an optional label that meets one is left out, though it comes first`() {
        // given
        val row = room.copy(plot = Rect(0f, 0f, 400f, 30f))
        val labels = listOf(
            ChartLabel(Offset(100f, 20f), 40f, 20f, optional = true),
            ChartLabel(Offset(130f, 20f), 40f, 20f),
        )

        // when
        val placed = placeLabels(labels, emptyList(), row)

        // then
        placed.map { it?.box?.left } shouldBe listOf(null, 110f)
    }

    @Test
    fun `in a run of labels that meet, all but the highest and the chosen may be left out`() {
        // given three labels side by side and one apart
        val labels = listOf(100f, 130f, 160f, 300f).map { ChartLabel(Offset(it, 20f), 40f, 20f) }

        // when
        val marked = optionalInRuns(labels, values = listOf(1.0, 3.0, 2.0, 0.5), chosen = 0, room = room)

        // then
        marked.map { it.optional } shouldBe listOf(false, false, true, false)
    }
}
