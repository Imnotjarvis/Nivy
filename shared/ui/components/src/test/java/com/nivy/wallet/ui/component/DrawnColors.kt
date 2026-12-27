package com.nivy.wallet.ui.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nivy.ui.testing.colorDistance
import java.awt.image.BufferedImage

/** From where to where a color goes in a picture: [across], and [down]. */
internal data class ColorBox(val across: IntRange, val down: IntRange)

/** Where [color] starts and ends in this picture. */
internal fun BufferedImage.box(color: Color): ColorBox {
    val (across, down) = points(color).unzip()
    return ColorBox(across.min()..across.max(), down.min()..down.max())
}

/** How many of this picture's pixels have [color], or one that can't be told from it. */
internal fun BufferedImage.count(color: Color): Int = points(color).size

private fun BufferedImage.points(color: Color): List<Pair<Int, Int>> = (0 until height).flatMap { y ->
    (0 until width).filter { x -> colorDistance(getRGB(x, y), color.toArgb()) < Same }.map { x -> x to y }
}

private const val Same = 30
