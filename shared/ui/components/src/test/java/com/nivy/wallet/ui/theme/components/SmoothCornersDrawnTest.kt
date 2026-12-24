package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.ShapeTop
import com.nivy.design.system.shapes.nestedShape
import com.nivy.design.system.shapes.outline
import com.nivy.design.system.shapes.smoothCorners
import com.nivy.design.utils.roundedTop
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * The app's corners as they're drawn, black on white: mirrored right to left, outlined to their very
 * edge, and whole on a block too short for their curve.
 */
class SmoothCornersDrawnTest {
    private var frame: BufferedImage? = null

    @get:Rule
    val paparazzi = measuringPaparazzi(screenHeight = ScreenHeight) { frame = it }

    @Before
    fun setup() {
        AppCornerRadius.setting = 32.dp
    }

    @After
    fun tearDown() {
        AppCornerRadius.setting = null
    }

    @Test
    fun `corners of different radii are mirrored right to left`() {
        // given
        val shape = smoothCorners(topStart = 40.dp, topEnd = 8.dp, bottomStart = 24.dp)

        // when
        val ltr = drawn { background(Color.Black, shape) }
        val rtl = drawn(LayoutDirection.Rtl) { background(Color.Black, shape) }

        // then
        furthestApart(ltr, rtl) { x -> ltr.width - 1 - x } shouldBeLessThan Same
        furthestApart(ltr, rtl) { x -> x } shouldBeGreaterThan Same
    }

    @Test
    fun `an outline follows its block's edge all the way round, 2 dp wide`() {
        outlineFollows(nestedShape(0.dp))
        outlineFollows(ShapeTop)
        outlineFollows(PillShape)
        outlineFollows(PillShape, height = 48.dp)
    }

    @Test
    fun `a block shorter than its corners' curve has the top of the whole curve`() {
        // when
        val short = drawn(height = 32.dp) { roundedTop(Color.Black) }
        val tall = drawn(height = 100.dp) { background(Color.Black, ShapeTop) }

        // then
        val rows = 0 until (32 * PxPerDp).toInt()
        furthestApart(short, tall, rows) { it } shouldBeLessThan Same
    }

    // Where the block's edge cuts through a pixel, its outline covers as much of it as its fill does;
    // down the middle, the outline is 2 dp at the top, and the rest is the page's.
    private fun outlineFollows(shape: Shape, height: Dp = 100.dp) {
        val filled = drawn(height = height) { background(Color.Black, shape) }
        val outlined = drawn(height = height) { outline(2.dp, Color.Black, shape) }

        val edge = filled.pixels().filter { (x, y) -> filled.getRGB(x, y) != Black && filled.getRGB(x, y) != White }
        edge.size shouldBeGreaterThan 0
        edge.maxOf { (x, y) -> colorDistance(filled.getRGB(x, y), outlined.getRGB(x, y)) } shouldBeLessThan Followed
        val middle = (0 until (height.value * PxPerDp / 2).toInt()).map { outlined.getRGB(outlined.width / 2, it) }
        middle.takeWhile { it == Black }.size shouldBe (2 * PxPerDp).toInt()
        middle.dropWhile { it == Black }.toSet() shouldBe setOf(White)
    }

    // A block across the screen, 16 dp from its sides, with [look].
    private fun drawn(
        direction: LayoutDirection = LayoutDirection.Ltr,
        height: Dp = 100.dp,
        look: Modifier.() -> Modifier,
    ): BufferedImage {
        paparazzi.snapshot {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    Spacer(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(height).look())
                }
            }
        }
        return frame!!
    }

    // How far apart the two are at most in color, [one]'s pixel at x beside [two]'s at [across] of it.
    private fun furthestApart(
        one: BufferedImage,
        two: BufferedImage,
        rows: IntRange = Rows,
        across: (Int) -> Int,
    ): Int = one.pixels(rows).maxOf { (x, y) -> colorDistance(one.getRGB(x, y), two.getRGB(across(x), y)) }

    private fun BufferedImage.pixels(rows: IntRange = Rows) =
        rows.flatMap { y -> (0 until width).map { x -> x to y } }
}

// The screen, in px, taller than wide to stay upright, and its rows with a block on them.
private const val ScreenHeight = 1_600
private val Rows = 0 until (100 * PxPerDp).toInt()

// Colors nearer than this, of the 765 from black to white, are the same: an edge's place in a pixel
// is rounded.
private const val Same = 60

// A third of a pixel: a curve's outline is drawn to a quarter of one, on every shape. A quarter circle
// round one of these corners would be a pixel and a half off.
private const val Followed = 255

private val Black = Color.Black.toArgb()
private val White = Color.White.toArgb()
