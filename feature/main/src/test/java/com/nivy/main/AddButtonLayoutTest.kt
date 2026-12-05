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
 * pill-shaped bar and on the classic one alike. On the island, it sits 8 dp inside the island's
 * end and bottom, and it and the menu's buttons have the corners of a block 8 dp inside another.
 * Measured on outlines, each row's leftmost and rightmost pixel of a button, as the + and the x
 * inside it differ.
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
                val place = PlusPlaces.getValue(style)
                assertPx("$style: the +'s height (px)", PlusSize, closed.size)
                assertPx("$style: its width (px)", PlusSize, closed.width())
                assertPx("$style: its room to the bottom (px)", place.bottom, closed.bottomRoom())
                assertPx("$style: its room to the end (px)", place.end, closed.endRoom())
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

    @Test
    fun `on the island, the + and the menu's buttons have nested corners, closed and open`() {
        // given the phone's radius, then one picked
        AppBottomBar.style = BottomBarStyle.ISLAND
        try {
            listOf(null, LargeRadius).forEach { setting ->
                AppCornerRadius.setting = setting
                try {
                    // when
                    val closed = render(expanded = false)
                    val open = render(expanded = true)

                    // then: the radius less the 8 dp they sit inside the island
                    val nested = AppCornerRadius.value - IslandInset.dp
                    assertCorners(closed, open, "island, ${AppCornerRadius.value}", nested)
                } finally {
                    AppCornerRadius.setting = null
                }
            }
        } finally {
            AppBottomBar.style = BottomBarStyle.PILL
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
    // with the page or the menu's surface around it; on the island, inside its edge, clear of the
    // shadow around it.
    private fun plus(image: BufferedImage): List<Row> {
        val region = Regions.getValue(AppBottomBar.style)
        return outline(image, xs = image.width - px(PlusRegion) until image.width - px(region.outsideEnd))
    }

    // The menu's last button, open: its end 12 dp before the +, so 92 dp from the right edge; on the
    // island, 8 dp before it, so 96 dp.
    private fun lastMenuButton(image: BufferedImage): List<Row> {
        val end = Regions.getValue(AppBottomBar.style).lastButtonEnd
        return outline(image, xs = image.width - px(end + LastButtonPart) until image.width - px(end - 4))
    }

    // Each row's first and last pixel of a button, from the +'s top, less 4 dp, to the bottom, or to
    // the island's.
    private fun outline(image: BufferedImage, xs: IntRange): List<Row> {
        val region = Regions.getValue(AppBottomBar.style)
        val top = image.height - px(region.band)
        return (top until image.height - px(region.outsideBottom)).mapNotNull { y ->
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
// 4 dp, or on the island 2 dp, under its top corner's curve; what's left out at the end and the
// bottom, up to a dp from the +, on the island its edge, its corners' curve and the shadow beyond;
// and the menu's last button's end.
private class Region(val band: Int, val outsideEnd: Int, val outsideBottom: Int, val lastButtonEnd: Int)

private val Regions = mapOf(
    BottomBarStyle.PILL to Region(band = 76, outsideEnd = 0, outsideBottom = 0, lastButtonEnd = 92),
    BottomBarStyle.CLASSIC to Region(band = 76, outsideEnd = 0, outsideBottom = 0, lastButtonEnd = 92),
    BottomBarStyle.ISLAND to Region(band = 82, outsideEnd = 23, outsideBottom = 16, lastButtonEnd = 96),
)

// The + is 64 dp: 16 dp from the screen's end and 8 dp above its bottom, level with the bar's
// tabs; on the island, 8 dp inside its end and bottom, the island 16 dp from the end and 8 dp up.
private const val PlusSize = 64

private class Place(val end: Int, val bottom: Int)

private val PlusPlaces = mapOf(
    BottomBarStyle.PILL to Place(end = 16, bottom = 8),
    BottomBarStyle.CLASSIC to Place(end = 16, bottom = 8),
    BottomBarStyle.ISLAND to Place(end = 24, bottom = 16),
)

// What sits inside the island sits this far in.
private const val IslandInset = 8

// Two corner radii a user can pick, either side of the phone's 16 dp.
private val SmallRadius = 8.dp
private val LargeRadius = 24.dp

// A channel's sum away from a color that an edge's blend can still be; and the room for it, on
// an edge between two frames, on an edge measured against its dp, and on a curve.
private const val Far = 90
private const val Tolerance = 1.0
private const val Edge = 1.5
private const val Corner = 1.5
