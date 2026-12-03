package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.base.model.Theme
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.model.MainTab
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * The bar's tabs sit in a tray: the blocks' margin from the screen's start, level with the + at
 * the bar's end and as tall, as far before it as the add menu's buttons are apart, its corners the
 * settings' radius. Measured on the bar as it's drawn: the tray is its fill's pixels, the + those
 * far from the page and the tray.
 */
class TabsTrayLayoutTest {
    private var frame: BufferedImage? = null
    private var tray = 0
    private var page = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @Test
    fun `the tabs' tray keeps the blocks' margin and lines up with the +`() {
        // when
        val image = render()

        // then
        val trayBox = image.trayBounds()
        val plusBox = image.plusBounds()
        assertEquals("the tray's start (px)", px(BlockMargin), trayBox.left.toDouble(), Edge)
        assertEquals("the tray's top (px), the +'s", plusBox.top.toDouble(), trayBox.top.toDouble(), Edge)
        assertEquals("the tray's bottom (px), the +'s", plusBox.bottom.toDouble(), trayBox.bottom.toDouble(), Edge)
        assertEquals("from the tray to the + (px)", px(TrayGap), (plusBox.left - trayBox.right - 1).toDouble(), Edge)
    }

    @Test
    fun `the tabs' tray has the settings' corner radius`() {
        // given
        AppCornerRadius.setting = Radius
        try {
            // when
            val image = render()

            // then: halfway down the corner's curve, its edge is R(1 - cos 30°) in from the side.
            val bounds = image.trayBounds()
            val y = bounds.top + (px(Radius) / 2).toInt()
            val start = (bounds.left..bounds.right).first { x -> image.getRGB(x, y) == tray }
            val r = px(Radius)
            val expected = r - sqrt(r * r - r * r / 4)
            assertEquals("the corner, halfway down (px)", expected, (start - bounds.left).toDouble(), Corner)
        } finally {
            AppCornerRadius.setting = null
        }
    }

    private fun render(): BufferedImage {
        paparazzi.snapshot {
            NivyPreview(theme = Theme.LIGHT) {
                tray = MaterialTheme.colorScheme.surfaceVariant.toArgb()
                page = MaterialTheme.colorScheme.background.toArgb()
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    BottomBar(
                        tab = MainTab.HOME,
                        selectTab = {},
                        expanded = false,
                        setExpanded = {},
                        onAddIncome = {},
                        onAddExpense = {},
                        onAddTransfer = {},
                        onAddPlannedPayment = {},
                        quickAdds = QuickAddsMenu(
                            quickAdds = persistentListOf(),
                            baseData = AppBaseData("EUR", persistentListOf(), persistentListOf()),
                            onQuickAdd = {},
                            onEditQuickAdd = {},
                            onEdit = {},
                        ),
                        showAddAccountModal = {},
                        onAddBudget = {},
                    )
                }
            }
        }
        return frame!!
    }

    // The tray: the bounds of its fill's pixels along the bar, left of the + and its gap.
    private fun BufferedImage.trayBounds(): Bounds = bounds(0 until width - px(PlusAndGap).toInt()) { it == tray }

    // The +: the bounds of what's far from the page and the tray at the bar's end.
    private fun BufferedImage.plusBounds(): Bounds =
        bounds(width - px(PlusRegion).toInt() until width) { distance(it, page) > Far && distance(it, tray) > Far }

    private fun BufferedImage.bounds(xs: IntRange, inside: (Int) -> Boolean): Bounds {
        val ys = height - px(BarBand).toInt() until height
        val points = ys.flatMap { y -> xs.filter { x -> inside(getRGB(x, y)) }.map { x -> x to y } }
        return Bounds(
            left = points.minOf { it.first },
            right = points.maxOf { it.first },
            top = points.minOf { it.second },
            bottom = points.maxOf { it.second },
        )
    }

    private fun distance(a: Int, b: Int) =
        listOf(16, 8, 0).sumOf { shift -> abs((a shr shift and 0xFF) - (b shr shift and 0xFF)) }

    private fun px(dp: Dp) = (dp.value * PxPerDp).toDouble()

    private class Bounds(val left: Int, val right: Int, val top: Int, val bottom: Int)
}

// measuringPaparazzi's Pixel 6 Pro: 3.5 px a dp.
private const val PxPerDp = 3.5f

// The blocks' margin; the add menu's buttons' gap, kept between the tray and the +.
private val BlockMargin = 16.dp
private val TrayGap = 12.dp

// The bar's 80 dp and a little; the +'s corner of the screen, 16 dp from the edge, 64 dp wide;
// the + and the gap before it, kept out of the tray's search.
private val BarBand = 84.dp
private val PlusRegion = 90.dp
private val PlusAndGap = 88.dp

// A radius a user can pick, over the phone's 16 dp.
private val Radius = 24.dp

// A channel's sum away from a color that an edge's blend can still be; the room on an edge, on
// a curve.
private const val Far = 90
private const val Edge = 1.5
private const val Corner = 1.5
