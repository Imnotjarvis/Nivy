package com.nivy.wallet.ui.theme.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.glass.AppGlass
import com.nivy.design.system.glass.glass
import com.nivy.design.system.glass.glassPage
import com.nivy.design.system.glass.glassPane
import com.nivy.design.system.glass.glassTint
import com.nivy.design.system.motion.CoveredDimAlpha
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.ShapeTop
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.theme.modal.NivyModal
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * Glass as it's drawn, measured on the frame. Off, it draws what the app drew without it. On, a
 * block is see-through and shows as the theme's color for it over the page, and what floats over
 * the page shows what's behind it, blurred: a bar the page under it, a dialog the screen as it is
 * under the dim.
 */
class GlassDrawingTest {
    private val frames = mutableListOf<BufferedImage>()
    private lateinit var colors: ColorScheme

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @After
    fun glassOff() {
        AppGlass.level = 0f
    }

    @Test
    fun `off, glass draws what a background draws`() {
        // when
        draw { Fills(glass = true) }
        draw { Fills(glass = false) }

        // then
        val (asGlass, asBackground) = frames
        differing(asGlass, asBackground) shouldBe 0
    }

    @Test
    fun `on, a block on the page shows as the theme's block color, under a lit rim`() {
        // given
        AppGlass.level = HalfClear

        // when
        draw {
            Spacer(Modifier.fillMaxSize())
            Block(Modifier.align(Alignment.Center))
        }

        // then
        val frame = frames.single()
        val middle = frame.width / 2 to frame.height / 2
        val topEdge = frame.width / 2 to (frame.height - (BlockSize * PxPerDp).toInt()) / 2 + 1
        colorDistance(frame.at(middle), colors.surfaceVariant.toArgb()) shouldBeLessThanOrEqual Rounding
        brightness(frame.at(topEdge)) shouldBeGreaterThan brightness(frame.at(middle))
    }

    @Test
    fun `on, a block shows what's under it`() {
        // given
        AppGlass.level = HalfClear

        // when
        draw {
            Spacer(Modifier.fillMaxSize())
            Spacer(Modifier.align(Alignment.Center).size(BlockSize.dp).background(Color.Red))
            Block(Modifier.align(Alignment.Center))
        }

        // then
        val frame = frames.single()
        val middle = frame.at(frame.width / 2 to frame.height / 2)
        colorDistance(middle, colors.surfaceVariant.toArgb()) shouldBeGreaterThan Apart
    }

    @Test
    fun `off, a bar is its color, whatever is under it`() {
        // when
        draw { HalvesUnderABar() }

        // then
        val frame = frames.single()
        val y = frame.height - (BarHeight * PxPerDp / 2).toInt()
        val row = (0 until frame.width).map { frame.getRGB(it, y) }
        row.count { colorDistance(it, colors.surface.toArgb()) > Rounding } shouldBe 0
    }

    @Test
    fun `on, a bar shows the page under it, blurred`() {
        // given
        AppGlass.level = 1f

        // when
        draw { HalvesUnderABar() }

        // then: dark where the page under it is dark, light where it's light, and between them a
        // slope many pixels wide, where the page's own edge is a pixel or two.
        val frame = frames.single()
        val inBar = frame.height - (BarHeight * PxPerDp / 2).toInt()
        val onPage = frame.height / 2
        brightness(frame.getRGB(frame.width - 1, inBar)) shouldBeGreaterThan brightness(frame.getRGB(0, inBar)) + Apart
        slope(frame, onPage) shouldBeLessThanOrEqual SharpEdge
        slope(frame, inBar) shouldBeGreaterThan BlurredEdge
    }

    @Test
    fun `on, a dialog's sheet shows the screen under it, blurred, as bright as it is under the dim`() {
        // given
        AppGlass.level = 1f

        // when
        draw {
            Halves(Modifier.fillMaxSize())
            NivyModal(id = null, visible = true, dismiss = {}, primaryAction = {}) {
                Spacer(Modifier.height(SheetHeight.dp))
            }
        }

        // then
        val frame = frames.single()
        val inSheet = frame.height - (SheetHeight * PxPerDp / 2).toInt()
        val underDim = (frame.height * DimmedAt).toInt()
        val dimmedWhite = (White * (1 - CoveredDimAlpha)).toInt() * Channels
        slope(frame, underDim) shouldBeLessThanOrEqual SharpEdge
        slope(frame, inSheet) shouldBeGreaterThan BlurredEdge
        brightness(frame.getRGB(frame.width - 1, underDim)) shouldBeLessThanOrEqual dimmedWhite + Rounding
        brightness(frame.getRGB(frame.width - 1, inSheet)) shouldBeGreaterThan dimmedWhite + Apart
    }

    private fun draw(content: @Composable BoxWithConstraintsScope.() -> Unit) = paparazzi.snapshot {
        NivyPreview(theme = Theme.LIGHT) {
            colors = MaterialTheme.colorScheme
            content()
        }
    }

    // Every kind of fill glass takes the place of, as glass or as the background it was.
    @Composable
    private fun Fills(glass: Boolean) {
        val colors = MaterialTheme.colorScheme
        val shape = MaterialTheme.shapes.medium
        fun fill(color: Color, tinted: Boolean = false) = when {
            !glass -> Modifier.background(color, shape)
            tinted -> Modifier.glassTint(color, shape)
            else -> Modifier.glass(color, shape)
        }
        // A rectangle that a clip shapes, and what floats over the page.
        val clipped = if (glass) {
            Modifier.glass(colors.surfaceVariant, rim = PillShape)
        } else {
            Modifier.background(colors.surfaceVariant)
        }
        val pane = if (glass) {
            Modifier.glassPane(colors.surface, ShapeTop)
        } else {
            Modifier.background(colors.surface, ShapeTop)
        }
        val fills = listOf(
            fill(colors.surfaceVariant),
            fill(colors.surface),
            fill(Nivy),
            fill(Nivy, tinted = true),
            Modifier.clip(PillShape).then(clipped),
            pane,
        )
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            fills.forEach { Spacer(Modifier.fillMaxWidth().height(FillHeight.dp).then(it)) }
        }
    }

    @Composable
    private fun Block(modifier: Modifier = Modifier) {
        Spacer(modifier.size(BlockSize.dp).glass(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium))
    }

    // A page black on its left half and white on its right, and a bar in the theme's surface over its bottom.
    @Composable
    private fun BoxWithConstraintsScope.HalvesUnderABar() {
        Halves(Modifier.glassPage().fillMaxSize())
        Spacer(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(BarHeight.dp)
                .glassPane(MaterialTheme.colorScheme.surface, rim = false)
        )
    }

    @Composable
    private fun Halves(modifier: Modifier = Modifier) {
        Row(modifier) {
            Spacer(Modifier.weight(1f).fillMaxHeight().background(Color.Black))
            Spacer(Modifier.weight(1f).fillMaxHeight().background(Color.White))
        }
    }

    private fun BufferedImage.at(point: Pair<Int, Int>) = getRGB(point.first, point.second)

    private fun differing(a: BufferedImage, b: BufferedImage): Int =
        (0 until a.width).sumOf { x -> (0 until a.height).count { y -> a.getRGB(x, y) != b.getRGB(x, y) } }

    // How many pixels of row [y] are between its left end's color and its right end's: the width of
    // the edge between the two halves there.
    private fun slope(frame: BufferedImage, y: Int): Int {
        val left = frame.getRGB(0, y)
        val right = frame.getRGB(frame.width - 1, y)
        return (0 until frame.width).count { x ->
            val pixel = frame.getRGB(x, y)
            colorDistance(pixel, left) > Rounding && colorDistance(pixel, right) > Rounding
        }
    }

    private fun brightness(pixel: Int) = colorDistance(pixel, Black)

    private companion object {
        const val HalfClear = 0.5f

        // Sizes in dp: a block, a fill's height, a bar's, a sheet's content's.
        const val BlockSize = 200
        const val FillHeight = 64
        const val BarHeight = 80
        const val SheetHeight = 400

        // A row of the page above the sheet, under the dim: this far down the frame.
        const val DimmedAt = 0.25

        // Two pixels the same but for rounding, and two clearly apart: sums of their channels' differences.
        const val Rounding = 6
        const val Apart = 60

        // The page's own edge between its halves is a pixel or two wide; blurred by 16 dp, dozens.
        const val SharpEdge = 2
        const val BlurredEdge = 40

        const val Black = 0xFF000000.toInt()
        const val White = 255
        const val Channels = 3
    }
}
