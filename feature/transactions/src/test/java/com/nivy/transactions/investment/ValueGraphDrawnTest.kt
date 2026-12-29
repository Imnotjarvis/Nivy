package com.nivy.transactions.investment

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.MediumWhite
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.transactions.investment.GraphSample.Gaining
import com.nivy.transactions.investment.GraphSample.LargeLosing
import com.nivy.transactions.investment.GraphSample.Losing
import com.nivy.transactions.investment.GraphSample.TooEarly
import com.nivy.transactions.investment.GraphSample.TwoWeeks
import com.nivy.transactions.investment.GraphSample.WithCash
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.component.ShadeAlpha
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/** What the graph of an investment's value shades, and where its dots are, by the colors of its pixels. */
class ValueGraphDrawnTest {
    private lateinit var frame: BufferedImage

    // Where the plot ends in it, with its lines, before the strip of their names.
    private var plotEnd = 0

    @get:Rule
    val paparazzi = measuringPaparazzi {
        frame = it
        plotEnd = lineEnd()
    }

    @Test
    fun `it's red where it was worth less than the money put in, and green before`() {
        // when: 640 more on October 18, and 620 less two weeks later: a loss from half way between them on
        draw(Losing, ValueRange.ThreeMonths)

        // then
        val red = across(shade(expenseRed(MediumWhite)))
        val green = across(shade(incomeGreen(MediumWhite)))
        val loss = Losing.over(ValueRange.ThreeMonths).graph!!.run { place(losses.single().from) }
        green.min() shouldBe (0.0 plusOrMinus OnePixel)
        green.max() shouldBeLessThan loss + OnePixel
        red.min() shouldBeGreaterThan loss - OnePixel
        red.max() shouldBeGreaterThan LineEnd
    }

    @Test
    fun `without a loss there's no red, and without a gain no green`() {
        draw(Gaining, ValueRange.ThreeMonths)
        across(shade(expenseRed(MediumWhite))).shouldBeEmpty()
        across(shade(incomeGreen(MediumWhite))).shouldNotBeEmpty()

        // It had lost since before them.
        draw(LargeLosing, TwoWeeks)
        across(shade(expenseRed(MediumWhite))).shouldNotBeEmpty()
        across(shade(incomeGreen(MediumWhite))).shouldBeEmpty()
    }

    @Test
    fun `the cash that isn't invested is grey, under the gain on all of it`() {
        // The edges of the dashes have a little of it too.
        draw(Gaining, ValueRange.All)
        across(shade(Gray)).size shouldBeLessThan 1_000

        draw(WithCash, ValueRange.All)
        across(shade(Gray)).size shouldBeGreaterThan 100_000
        down(shade(Gray), at = NearNow).min() shouldBeGreaterThan down(shade(incomeGreen(MediumWhite)), NearNow).max()
    }

    @Test
    fun `the dot at its start is whole, and so is one held there`() {
        draw(Gaining, ValueRange.All)
        across(Nivy).min() * plotWidth shouldBe (-3.0 * PxPerDp plusOrMinus 1.5)

        draw(Gaining, ValueRange.All, held = 0)
        across(Nivy).min() * plotWidth shouldBe (-4.5 * PxPerDp plusOrMinus 1.5)
    }

    @Test
    fun `with nothing to draw it's blank`() {
        draw(Gaining, TooEarly)

        val all = frame.getRGB(0, 0, frame.width, GraphHeight, null, 0, frame.width)
        all.distinct().size shouldBe 1
    }

    // The graph alone, on the panel's color, from the frame's top and left and as wide as it.
    private fun draw(account: ValueHistory, range: ValueRange, held: Int? = null) = paparazzi.snapshot {
        NivyPreview(timeProvider = Now) {
            Box(Modifier.background(MediumWhite)) {
                ValueGraphPlot(account.over(range).graph, GraphDates(persistentListOf(), ends = false), held) {}
            }
        }
    }

    private fun shade(color: Color) = color.copy(alpha = ShadeAlpha).compositeOver(MediumWhite)

    // How far across the plot, from 0 to 1, each pixel of a color is.
    private fun across(color: Color): List<Double> = pixels(color).map { (x, _) -> (x - PlotLeft) / plotWidth }

    // How far down the frame those of a color are in one column, [at] a place across the plot.
    private fun down(color: Color, at: Double): List<Int> {
        val column = (PlotLeft + at * plotWidth).toInt()
        return pixels(color).filter { (x, _) -> x == column }.map { (_, y) -> y }
    }

    // On the plot, not on the names beside it, whose edges are of any grey.
    private fun pixels(color: Color): List<Pair<Int, Int>> = (0 until GraphHeight).flatMap { y ->
        (0..plotEnd).filter { x -> colorDistance(frame.getRGB(x, y), color.toArgb()) < Same }.map { x -> x to y }
    }

    private val plotWidth: Double get() = plotEnd + 1 - PlotLeft

    // The end of the line that the least is over, 0 for none.
    private fun lineEnd(): Int = (0 until GraphHeight)
        .map { y -> (0 until frame.width).filter { x -> colorDistance(frame.getRGB(x, y), Line) < SameLine } }
        .maxBy { it.size }
        .lastOrNull() ?: 0

    private companion object {
        const val PlotLeft = 8 * PxPerDp
        const val GraphHeight = 600
        const val Same = 12
        const val SameLine = 3
        val Line = White.toArgb()

        // A pixel's part of the plot, and a little for the edges.
        const val OnePixel = 0.003
        const val LineEnd = 0.99
        const val NearNow = 0.95
    }
}
