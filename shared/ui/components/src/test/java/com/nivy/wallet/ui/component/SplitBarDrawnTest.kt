package com.nivy.wallet.ui.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/** A bar split into parts, as it's drawn: one bar, round at its two ends, with the parts told apart inside it. */
class SplitBarDrawnTest {
    private lateinit var picture: BufferedImage

    @get:Rule
    val paparazzi = measuringPaparazzi { picture = it }

    @Test
    fun `it ends as it starts, and only a gap of 2 dp is between two parts`() {
        // when: a part of nothing has no gap of its own
        val colors = listOf(Color.Red, Color.Green, Color.Blue)
        draw(5.0 to Color.Red, 0.0 to Color.Black, 3.0 to Color.Green, 0.5 to Color.Blue, 0.0 to Color.Black)

        // then: near the top, halfway and near the foot
        val (red, _, blue) = colors.map { picture.box(it) }
        listOf(red.down.first + 2, red.down.middle, red.down.last - 2).forEach { y ->
            val parts = (0 until picture.width).filter { x ->
                colors.any { colorDistance(picture.getRGB(x, y), it.toArgb()) < Same }
            }.runs()
            parts.size shouldBe colors.size
            parts.zipWithNext { part, next -> (next.first - part.last - 1) / PxPerDp shouldBe (2.0 plusOrMinus Pixel) }
            val start = parts.first().first - red.across.first
            val end = blue.across.last - parts.last().last
            end.toDouble() shouldBe (start.toDouble() plusOrMinus 1.0)
            if (y != red.down.middle) start shouldBeGreaterThan 0
        }
        blue.across.last - red.across.first + 1.0 shouldBe (picture.width - 2 * 8 * PxPerDp plusOrMinus 1.0)
    }

    private fun draw(vararg parts: Pair<Double, Color>) = paparazzi.snapshot {
        NivyPreview { SplitBar(parts.toList()) }
    }

    private val IntRange.middle get() = (first + last) / 2

    private companion object {
        const val Same = 30

        // One of the picture's, in dp.
        const val Pixel = 1 / PxPerDp
    }
}
