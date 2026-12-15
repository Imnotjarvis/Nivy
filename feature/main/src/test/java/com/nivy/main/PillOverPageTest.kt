package com.nivy.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Nivy
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * The pill-shaped bar floats over the page: no band of the page's color behind it, nothing fading
 * above it. Around its tray and the +, at the screen's sides, between them, above them and under
 * them to the screen's bottom edge, the page shows. The tray stands on its own: the theme's surface
 * inside a 1 dp edge, so a card of the cards' grey passing behind it doesn't merge with it.
 * Measured on the bar as it's drawn over a page of a color of its own, and over a block of the
 * cards' grey: the tray is its fill's pixels inside its edge, the + its accent's.
 */
class PillOverPageTest {
    private var frame: BufferedImage? = null
    private var surface = 0
    private var edge = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @Test
    fun `the page shows around the tray and the +, nothing fading above them`() {
        // when
        val image = render(Theme.LIGHT) { Box(Modifier.fillMaxSize().background(Page)) }

        // then
        val page = Page.toArgb()
        val middle = image.height - px(BarHeight / 2)
        val trayX = px(TrayMiddle)
        val plusX = image.width - px(PlusEnd + PlusSize / 2)
        val places = mapOf(
            "beside the tray" to (px(BlockMargin / 2) to middle),
            "between the tray and the +" to (image.width - px(PlusEnd + PlusSize + TrayGap / 2) to middle),
            "beside the +" to (image.width - px(PlusEnd / 2) to middle),
            "above the tray" to (trayX to image.height - px(BarHeight - Inset / 2)),
            "above the +" to (plusX to image.height - px(BarHeight - Inset / 2)),
            "under the tray, at the bottom edge" to (trayX to image.height - 1),
            "under the +, at the bottom edge" to (plusX to image.height - 1),
            "at the screen's bottom corner" to (1 to image.height - 1),
        )
        val hidden = places.filter { (_, at) -> colorDistance(image.getRGB(at.first, at.second), page) > Shaded }
        assertEquals(
            "where the page doesn't show",
            "",
            hidden.entries.joinToString { (place, at) -> "$place: ${image.getRGB(at.first, at.second).hex()}" },
        )
        val bar = image.height - px(BarHeight)
        val faded = (bar - px(Fade) until bar).flatMap { y -> (0 until image.width step Step).map { x -> x to y } }
            .count { (x, y) -> colorDistance(image.getRGB(x, y), page) > Shaded }
        assertEquals("pixels over the bar's top, $Fade dp up, that aren't the page", 0, faded)
        val ring = image.getRGB(px(BlockMargin) + 1, middle)
        assertEquals("the tray's edge, ${ring.hex()}, is the cards' grey", true, colorDistance(ring, edge) < Near)
    }

    @Test
    fun `the tray is the surface inside a 1 dp edge, apart from a card of its grey behind it`() {
        listOf(Theme.LIGHT, Theme.DARK).forEach { theme ->
            // when
            val image = render(theme) {
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(CardHeight.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
            }

            // then
            val ys = image.height - px(BarHeight) until image.height
            val fill = image.bounds(0 until image.width - px(PlusEnd + PlusSize), ys) { it == surface }
            assertNotNull("$theme: the tray's fill, the surface, over the card", fill)
            val plus = image.bounds(image.width - px(PlusEnd + PlusSize) until image.width, ys) {
                colorDistance(it, Accent) < Near
            }!!
            assertDp("$theme: the tray's fill's start", BlockMargin + Edge, dp(fill!!.left))
            val end = dp(image.width - (fill.right + 1))
            assertDp("$theme: its end, before the +", PlusEnd + PlusSize + TrayGap + Edge, end)
            assertDp("$theme: its top, inside the +'s", dp(plus.top) + Edge, dp(fill.top))
            assertDp("$theme: its bottom, inside the +'s", dp(plus.bottom) - Edge, dp(fill.bottom))
        }
    }

    // Home's bar over [behind], the page.
    private fun render(theme: Theme, behind: @Composable BoxScope.() -> Unit): BufferedImage {
        paparazzi.snapshot {
            NivyPreview(theme = theme) {
                surface = MaterialTheme.colorScheme.surface.toArgb()
                edge = MaterialTheme.colorScheme.surfaceVariant.toArgb()
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize(), content = behind)
                    SampleBottomBar()
                }
            }
        }
        return frame!!
    }

    private fun assertDp(message: String, expected: Double, actual: Double) =
        assertEquals("$message (dp)", expected, actual, Tolerance)

    private fun Int.hex() = "#%06X".format(this and 0xFFFFFF)

    private fun px(dp: Int) = (dp * PxPerDp).toInt()

    private fun dp(px: Int) = px / PxPerDp
}

// Pixels' bounds, inclusive.
private class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int)

// The bounds of the pixels in [xs] and [ys] that are [inside], or null if there are none.
private fun BufferedImage.bounds(xs: IntRange, ys: IntRange, inside: (Int) -> Boolean): Bounds? {
    var left = Int.MAX_VALUE
    var right = Int.MIN_VALUE
    var top = Int.MAX_VALUE
    var bottom = Int.MIN_VALUE
    for (y in ys) {
        for (x in xs) {
            if (inside(getRGB(x, y))) {
                left = minOf(left, x)
                right = maxOf(right, x)
                top = minOf(top, y)
                bottom = maxOf(bottom, y)
            }
        }
    }
    return if (left > right) null else Bounds(left, top, right, bottom)
}

// A page of a color of its own, far from the theme's; a block of the cards' grey, taller than the bar.
private val Page = Color(0xFF2C5BD0)
private const val CardHeight = 120

// In dp: the bar's height; the tray and the + 8 dp inside it; the blocks' margin; the +, 16 dp from
// the screen's end; the gap between the tray and it; the tray's middle; how far above the bar the
// page used to fade into its band.
private const val BarHeight = 80
private const val Inset = 8
private const val BlockMargin = 16
private const val PlusEnd = 16
private const val PlusSize = 64
private const val TrayGap = 12
private const val TrayMiddle = 100
private const val Fade = 16

// The tray's edge, around its fill, in dp.
private const val Edge = 1.0

// The accent, the + on Home, and how near its pixels and the edge's are to their color.
private val Accent = Nivy.toArgb()
private const val Near = 40

// A channels' sum away from the page that its pixels can be in the tray's shadow: the band, the
// theme's background, is several times as far.
private const val Shaded = 120

// Every fourth pixel along a row is measured; room on a measured edge, in dp, a pixel's blend.
private const val Step = 4
private const val Tolerance = 0.5
