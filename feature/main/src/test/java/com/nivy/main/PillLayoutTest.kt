package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.awt.image.BufferedImage
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The pill: one, centered, 25 dp from each side of the screen, 64 dp tall and 8 dp inside the bar's
 * 80 dp, its corners the settings' radius. Its four tabs share its width before the +'s slot at its
 * end, 68 dp, which ends on the pill's. In a window too narrow for them to keep 48 dp each at that,
 * as split screen can make one, its margins shrink alike so they do, but never under 8 dp: there,
 * the tabs get what's left. Measured on the bar as it's drawn, the pill by its 1 dp edge's pixels,
 * and on the tabs' and the +'s nodes, as laid out.
 */
@RunWith(TestParameterInjector::class)
class PillLayoutTest {
    /**
     * A window [width] px wide, at 3.5 px a dp, where the pill keeps [margin] dp from each side and
     * each tab is [tab] dp wide.
     */
    enum class Window(val width: Int, val margin: Double, val tab: Double) {
        // A Pixel 6 Pro's 411 dp and a small phone's 320 dp: the pill's 25 dp, the tabs wider than 48 dp.
        Phone(1440, 25.0, (1440 / PxPerDp - 2 * 25 - 68) / 4),
        Small(1120, 25.0, 50.5),

        // Split screen: the margins give way, so the tabs keep 48 dp, until they're down to 8 dp.
        Narrow(1050, 20.0, 48.0),
        Narrowest(910, 8.0, 44.0),
    }

    private var root: RootForTest? = null
    private var frame: BufferedImage? = null
    private var placed: Map<String, Placed> = emptyMap()
    private var edge = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { image ->
        frame = image
        placed = root!!.tagged()
    }

    @Test
    fun `the pill is centered, as far from each side as the window allows, 64 dp tall and 8 dp inside the bar`(
        @TestParameter window: Window,
    ) {
        // when
        val image = render(window)

        // then
        val pill = image.pillBounds()
        val at = "${window.width} px wide"
        assertEquals("$at: the pill's start (px)", px(window.margin), pill.left.toDouble(), Edge)
        assertEquals("$at: its end, from the screen's (px)", px(window.margin), image.width - (pill.right + 1.0), Edge)
        val top = image.height - pill.top.toDouble()
        assertEquals("$at: its top, from the screen's bottom (px)", px(PillTop), top, Edge)
        assertEquals("$at: its bottom, from the screen's (px)", px(BarInset), image.height - (pill.bottom + 1.0), Edge)
    }

    @Test
    fun `the tabs share the pill's width before the +'s slot, which ends on the pill's end`(
        @TestParameter window: Window,
    ) {
        // when
        render(window)

        // then
        val at = "${window.width} px wide"
        val screen = window.width / PxPerDp
        val tabs = MainTabs.map { placed.getValue(it) }
        val plus = placed.getValue(PlusTag)
        assertDp("$at: Home's start, the pill's", window.margin, tabs.first().left)
        tabs.forEachIndexed { index, tab ->
            assertDp("$at: ${MainTabs[index]}'s width", window.tab, tab.width)
        }
        tabs.zipWithNext().forEachIndexed { index, (tab, next) ->
            assertDp("$at: ${MainTabs[index]}'s end, the next one's start", next.left, tab.right)
        }
        assertDp("$at: Trends' end, the +'s slot's start", plus.left, tabs.last().right)
        assertDp("$at: the slot's width", SlotWidth, plus.width)
        assertDp("$at: its end, the pill's, from the screen's", window.margin, screen - plus.right)
    }

    @Test
    fun `the pill has the settings' corner radius`() {
        // given
        AppCornerRadius.setting = Radius
        try {
            // when
            val image = render(Window.Phone)

            // then: halfway down the corner's curve, its edge is R(1 - cos 30°) in from the side.
            val bounds = image.pillBounds()
            val y = bounds.top + (px(Radius.value.toDouble()) / 2).toInt()
            val start = (bounds.left..bounds.right).first { x -> image.getRGB(x, y) == edge }
            val r = px(Radius.value.toDouble())
            val expected = r - sqrt(r * r - r * r / 4)
            assertEquals("the corner, halfway down (px)", expected, (start - bounds.left).toDouble(), Corner)
        } finally {
            AppCornerRadius.setting = null
        }
    }

    // Home's bar, in a window as wide as [window].
    private fun render(window: Window): BufferedImage {
        paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = window.width))
        paparazzi.snapshot {
            NivyPreview(theme = Theme.LIGHT) {
                root = LocalView.current as RootForTest
                edge = MaterialTheme.colorScheme.surfaceVariant.toArgb()
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    SampleBottomBar()
                }
            }
        }
        return frame!!
    }

    // The pill: the bounds of its edge's pixels, the cards' grey, along the bar.
    private fun BufferedImage.pillBounds(): Bounds {
        val ys = height - px(BarBand).roundToInt() until height
        val points = ys.flatMap { y -> (0 until width).filter { x -> getRGB(x, y) == edge }.map { x -> x to y } }
        return Bounds(
            left = points.minOf { it.first },
            right = points.maxOf { it.first },
            top = points.minOf { it.second },
            bottom = points.maxOf { it.second },
        )
    }

    private fun assertDp(message: String, expected: Double, actual: Double) =
        assertEquals("$message (dp)", expected, actual, Tolerance)

    private fun px(dp: Double) = dp * PxPerDp

    // Pixels' bounds, inclusive.
    private class Bounds(val left: Int, val right: Int, val top: Int, val bottom: Int)
}

// The main screen's tabs, start to end, by the tags their names give them.
private val MainTabs = listOf("home", "accounts", "budgets", "trends")

// In dp: the pill's top from the screen's bottom, 8 dp inside the bar's 80 dp, and its bottom; the
// +'s slot, its 8 dp gap after the tabs, its 56 dp button and the 4 dp to the pill's end; the bar's
// 80 dp and a little, where the pill is looked for.
private const val PillTop = 72.0
private const val BarInset = 8.0
private const val SlotWidth = 68.0
private const val BarBand = 84.0

// A radius a user can pick, over the phone's 16 dp.
private val Radius: Dp = 24.dp

// The room on an edge's pixels, on a curve's, and on a node's dp, as layout rounds it.
private const val Edge = 1.5
private const val Corner = 1.5
private const val Tolerance = 0.5
