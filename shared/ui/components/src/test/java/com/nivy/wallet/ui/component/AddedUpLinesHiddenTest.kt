package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Black
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/** A chart whose ends have their amounts keeps its lines where they are while amounts are hidden, without them. */
class AddedUpLinesHiddenTest {
    private lateinit var frame: BufferedImage

    @get:Rule
    val paparazzi = measuringPaparazzi(screenHeight = 800) { frame = it }

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
    }

    @Test
    fun `hidden, the lines stay where they are and their ends' amounts are left out`() {
        // when
        val shown = draw(hidden = false)
        val hidden = draw(hidden = true)

        // then
        listOf(Color.Blue, Color.Red).forEach { line -> hidden.box(line) shouldBe shown.box(line) }
        shown.count(Black) shouldBeGreaterThan 0
        hidden.count(Black) shouldBe 0
    }

    private fun draw(hidden: Boolean): BufferedImage {
        AmountPrivacy.hidden = hidden
        paparazzi.snapshot {
            NivyPreview {
                Box(Modifier.padding(16.dp)) {
                    AddedUpLines(
                        count = 30,
                        lines = listOf(
                            List(20) { it * 100.0 } to Color.Blue,
                            List(20) { it * 40.0 } to Color.Red,
                        ),
                        currency = "EUR",
                    )
                }
            }
        }
        return frame
    }

    // Where [color] starts and ends, across and down.
    private fun BufferedImage.box(color: Color): List<Int> {
        val points = points(color)
        val (across, down) = points.unzip()
        return listOf(across.min(), across.max(), down.min(), down.max())
    }

    private fun BufferedImage.count(color: Color): Int = points(color).size

    private fun BufferedImage.points(color: Color): List<Pair<Int, Int>> = (0 until height).flatMap { y ->
        (0 until width).filter { x -> colorDistance(getRGB(x, y), color.toArgb()) < Same }.map { x -> x to y }
    }

    private companion object {
        const val Same = 30
    }
}
