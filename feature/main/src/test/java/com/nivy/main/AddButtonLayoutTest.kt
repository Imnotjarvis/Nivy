package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.Theme
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import kotlin.math.sqrt

/**
 * The + at the bar's end stays as it is when it opens the add menu, only turning into an x: the
 * same place, size and corners, the settings' corner radius, as the menu's buttons have; on the
 * pill-shaped bar and on the classic one alike. Measured on outlines, each row's leftmost and
 * rightmost pixel of a button, as the + and the x inside it differ.
 */
class AddButtonLayoutTest {
    private var frame: BufferedImage? = null
    private var surface = 0
    private var tray = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @Test
    fun `the + keeps its place, size and corners as the add menu opens`() {
        BottomBarStyle.entries.forEach { style ->
            // given
            AppBottomBar.style = style
            try {
                val closed = plus(render(expanded = false))

                // when
                val open = plus(render(expanded = true))

                // then
                assertPx("$style: the +'s height (px)", PlusSize, closed.size)
                assertPx("$style: its width (px)", PlusSize, closed.width())
                assertPx("$style: its room to the bottom (px)", PlusBottom, closed.bottomRoom())
                assertPx("$style: its room to the end (px)", PlusEnd, closed.endRoom())
                assertEquals("$style: rows of the button", closed.size, open.size)
                closed.zip(open).forEachIndexed { row, (before, after) ->
                    val at = "$style, row $row"
                    assertEquals("$at: the button's top (px)", before.y.toDouble(), after.y.toDouble(), Tolerance)
                    assertEquals("$at: its left edge (px)", before.first.toDouble(), after.first.toDouble(), Tolerance)
                    assertEquals("$at: its right edge (px)", before.last.toDouble(), after.last.toDouble(), Tolerance)
                }
            } finally {
                AppBottomBar.style = BottomBarStyle.PILL
            }
        }
    }

    @Test
    fun `the + and the menu's buttons have the settings' corner radius, closed and open`() {
        listOf(SmallRadius, LargeRadius).forEach { radius ->
            // given
            AppCornerRadius.setting = radius
            try {
                // when
                val closed = render(expanded = false)
                val open = render(expanded = true)

                // then
                assertCorners(closed, open, "$radius", radius)
            } finally {
                AppCornerRadius.setting = null
            }
        }
    }

    private fun assertCorners(closed: BufferedImage, open: BufferedImage, at: String, radius: Dp) {
        val expected = cornerInset(radius)
        assertEquals("closed, $at: the +'s corner (px)", expected, plus(closed).startInset(radius), Corner)
        assertEquals("open, $at: the +'s corner (px)", expected, plus(open).startInset(radius), Corner)
        assertEquals(
            "open, $at: the menu's last button's corner (px)",
            expected,
            lastMenuButton(open).endInset(radius),
            Corner,
        )
    }

    private fun render(expanded: Boolean): BufferedImage {
        val state = if (expanded) "open" else "closed"
        paparazzi.snapshot(name = "${AppBottomBar.style} $state ${AppCornerRadius.value}") {
            NivyPreview(theme = Theme.LIGHT) {
                surface = MaterialTheme.colorScheme.surface.toArgb()
                tray = MaterialTheme.colorScheme.surfaceVariant.toArgb()
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    SampleBottomBar(expanded = expanded)
                }
            }
        }
        return frame!!
    }

    // The + in the bottom right corner, 64 dp, 16 dp from the edge, 8 dp above the screen's bottom,
    // with the page or the menu's surface around it.
    private fun plus(image: BufferedImage): List<Row> =
        outline(image, xs = image.width - px(PlusRegion) until image.width)

    // The menu's last button, open: its end 12 dp before the +, so 92 dp from the right edge.
    private fun lastMenuButton(image: BufferedImage): List<Row> {
        val xs = image.width - px(LastButtonEnd + LastButtonPart) until image.width - px(LastButtonEnd - 4)
        return outline(image, xs)
    }

    // Each row's first and last pixel of a button, from the +'s top, less 4 dp, to the bottom.
    private fun outline(image: BufferedImage, xs: IntRange): List<Row> {
        val top = image.height - px(Band)
        return (top until image.height).mapNotNull { y ->
            val inRow = xs.filter { x -> button(image.getRGB(x, y)) }
            if (inRow.isEmpty()) null else Row(y, inRow.first()..inRow.last())
        }
    }

    private fun assertPx(message: String, dp: Int, actual: Int) =
        assertEquals(message, px(dp).toDouble(), actual.toDouble(), Edge)

    private fun List<Row>.width() = maxOf { it.last } + 1 - minOf { it.first }

    private fun List<Row>.bottomRoom() = frame!!.height - (last().y + 1)

    private fun List<Row>.endRoom() = frame!!.width - (maxOf { it.last } + 1)

    // How far in from its straight side a corner of [radius] is, halfway down its curve: a
    // quarter circle's x at half its height, R(1 - cos 30°).
    private fun cornerInset(radius: Dp): Double {
        val r = radius.value * PxPerDp
        return r - sqrt(r * r - (r / 2) * (r / 2))
    }

    private fun List<Row>.startInset(radius: Dp): Double {
        val row = this[(radius.value * PxPerDp / 2).toInt()]
        return (row.first - minOf { it.first }).toDouble()
    }

    private fun List<Row>.endInset(radius: Dp): Double {
        val row = this[(radius.value * PxPerDp / 2).toInt()]
        return (maxOf { it.last } - row.last).toDouble()
    }

    // A pixel of a button, its fill or the edge's blend: far from the surface and the tabs' tray.
    private fun button(pixel: Int) = colorDistance(pixel, surface) > Far && colorDistance(pixel, tray) > Far

    private fun px(dp: Int) = (dp * PxPerDp).toInt()

    private class Row(val y: Int, range: IntRange) {
        val first = range.first
        val last = range.last
    }
}

// The +'s corner of the screen, and how much of the menu's last button is looked at.
private const val PlusRegion = 90
private const val LastButtonPart = 30

// Where to look, in dp from the screen's bottom and end: the band of rows from the +'s top, less
// 4 dp, under its top corner's curve; and the menu's last button's end.
private const val Band = 76
private const val LastButtonEnd = 92

// The + is 64 dp: 16 dp from the screen's end and 8 dp above its bottom, level with the bar's tabs.
private const val PlusSize = 64
private const val PlusEnd = 16
private const val PlusBottom = 8

// Two corner radii a user can pick, either side of the phone's 16 dp.
private val SmallRadius = 8.dp
private val LargeRadius = 24.dp

// A channel's sum away from a color that an edge's blend can still be; and the room for it, on
// an edge between two frames, on an edge measured against its dp, and on a curve.
private const val Far = 90
private const val Tolerance = 1.0
private const val Edge = 1.5
private const val Corner = 1.5
