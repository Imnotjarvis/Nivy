package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Green
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.ui.R
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.MainTab
import com.nivy.wallet.ui.theme.components.BottomBarFab
import com.nivy.wallet.ui.theme.components.BottomBarTab
import com.nivy.wallet.ui.theme.components.TabsBottomBar
import com.nivy.wallet.ui.theme.components.bottomBarColor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.awt.image.BufferedImage
import kotlin.math.roundToInt

/**
 * On the classic bar, the main screen's tabs, their icons alone, mirror the + at its other end: the
 * first one's middle is as far from the screen's start, 48 dp, as the +'s is from its end, and the
 * tabs' middles are evenly spaced from there to the +'s, the + as the next one. Each tab can be
 * tapped across all of its share: as wide as the spacing, as tall as the bar. Its color alone shows
 * the current tab: no mark. Named tabs, much wider, as Loans' are, keep their room: from 8 dp past
 * the screen's start to 8 dp before the +, in halves. On a phone 411 dp wide and on one 320 dp
 * wide, left to right and right to left, where it all runs from the right. Measured on the tabs'
 * nodes, found by the tags their names give them, and the +'s, each whole as it's laid out, from
 * the screen's start; the mark's place on the frame.
 */
@RunWith(TestParameterInjector::class)
class ClassicTabsLayoutTest(
    @TestParameter
    private val phone: Phone,
    @TestParameter
    private val direction: LayoutDirection,
) {
    /** A phone [width] px wide, at the Pixel 6 Pro's 3.5 px a dp: its own 411 dp, and a small one's 320 dp. */
    enum class Phone(val width: Int) { Wide(1440), Narrow(1120) }

    private var root: RootForTest? = null
    private var frame: BufferedImage? = null
    private var placed: Map<String, Placed> = emptyMap()
    private var home = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { image ->
        frame = image
        placed = root!!.tagged()
    }

    @Before
    fun classic() {
        AppBottomBar.style = BottomBarStyle.CLASSIC
    }

    @After
    fun pill() {
        AppBottomBar.style = BottomBarStyle.PILL
    }

    @Test
    fun `the first tab's middle is 48 dp in, as far as the +'s is from the end`() {
        // when
        render { SampleBottomBar() }

        // then
        assertDp("Home's middle, from the start", FirstMiddle, start("home").middle)
        assertDp("the +'s middle, from the end", FirstMiddle, screen() - start(PlusTag).middle)
    }

    @Test
    fun `the tabs' middles are evenly spaced up to the +'s, each tab as wide as the spacing`() {
        // when
        render { SampleBottomBar() }

        // then
        val tabs = MainTabs.map { start(it) }
        val plus = start(PlusTag)
        val spacing = (screen() - 2 * FirstMiddle) / tabs.size
        (tabs + plus).zipWithNext().forEachIndexed { index, (tab, next) ->
            assertDp("from ${MainTabs[index]}'s middle to the next one's", spacing, next.middle - tab.middle)
        }
        tabs.forEachIndexed { index, tab ->
            assertDp("${MainTabs[index]}'s width, the spacing", spacing, tab.width)
            assertDp("${MainTabs[index]}'s height, the bar's", BarHeight, tab.height)
        }
    }

    @Test
    fun `no mark shows the current tab, its color alone`() {
        // when
        render { SampleBottomBar() }

        // then: above the icons, where the mark was, and under them, nothing of Home's color but
        // the +, the accent too
        val image = frame!!
        val bar = image.height - px(BarHeight)
        val plus = placed.getValue(PlusTag)
        val rows = (bar until bar + px(IconsTop)) + (bar + px(IconsBottom) until image.height)
        val marked = rows.sumOf { y ->
            (0 until image.width).count { x ->
                x / PxPerDp !in plus.left..plus.right && colorDistance(image.getRGB(x, y), home) < Near
            }
        }
        assertEquals("${phone.width} px wide, $direction: pixels of Home's color around the icons", 0, marked)
    }

    @Test
    fun `named tabs keep their room, from 8 dp in to 8 dp before the +`() {
        // when: Loans' tabs, as its bar has them
        render {
            TabsBottomBar(
                tabs = {
                    LoanTab("Pending", selected = true, color = Nivy)
                    LoanTab("Completed", selected = false, color = Green)
                },
            )
            BottomBarFab(
                backgroundColor = Nivy,
                contentDescription = "New loan",
                modifier = Modifier.testTag(PlusTag),
            ) {}
        }

        // then
        val pending = start("pending")
        val completed = start("completed")
        assertDp("Pending's start", NamedTabsRoom, pending.left)
        assertDp("Pending's end, Completed's start", completed.left, pending.right)
        assertDp("Pending's width, Completed's", completed.width, pending.width)
        assertDp("Completed's end", start(PlusTag).left - NamedTabsRoom, completed.right)
    }

    // [content] on the whole of the phone's screen, as the main screen has it, in the direction.
    private fun render(content: @Composable BoxWithConstraintsScope.() -> Unit) {
        paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = phone.width))
        paparazzi.snapshot {
            NivyPreview(theme = Theme.LIGHT) {
                root = LocalView.current as RootForTest
                home = MainTab.HOME.bottomBarColor.toArgb()
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    BoxWithConstraints(Modifier.fillMaxSize(), content = content)
                }
            }
        }
    }

    // The node tagged [tag], from the screen's start: its left, or its right in a right-to-left
    // layout, mirrored.
    private fun start(tag: String): Placed {
        val node = placed.getValue(tag)
        return when (direction) {
            LayoutDirection.Ltr -> node
            LayoutDirection.Rtl -> Placed(screen() - node.right, node.top, node.width, node.height)
        }
    }

    private fun screen() = phone.width / PxPerDp

    private fun assertDp(message: String, expected: Double, actual: Double) =
        assertEquals("${phone.width} px wide, $direction: $message (dp)", expected, actual, Tolerance)

    private fun px(dp: Double) = (dp * PxPerDp).roundToInt()
}

// A tab of Loans' bar: its icon and its name.
@Composable
private fun RowScope.LoanTab(name: String, selected: Boolean, color: Color) =
    BottomBarTab(R.drawable.ic_custom_loan_s, name, selected, color) {}

// The main screen's tabs, start to end, by the tags their names give them.
private val MainTabs = listOf("home", "accounts", "budgets", "trends")

// In dp: the first tab's middle, the +'s from the end, 16 dp from it and half its 64 dp; the bar's
// height, under its hairline; how far down it the icons, 24 dp in its middle, start and end, with
// room for the pop; named tabs' room after the screen's start and before the +.
private const val FirstMiddle = 48.0
private const val BarHeight = 80.0
private const val IconsTop = 24.0
private const val IconsBottom = 56.0
private const val NamedTabsRoom = 8.0

// Channels' sum away from Home's color that's still it; how far a measure can be off, in dp.
private const val Near = 40
private const val Tolerance = 0.5
